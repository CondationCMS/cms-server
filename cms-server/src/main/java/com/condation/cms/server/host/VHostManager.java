package com.condation.cms.server.host;

/*-
 * #%L
 * CMS Server
 * %%
 * Copyright (C) 2023 - 2026 CondationCMS
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 * #L%
 */

import com.condation.cms.api.Constants;
import com.condation.cms.api.eventbus.EventBus;
import com.condation.cms.api.eventbus.events.lifecycle.HostReadyEvent;
import com.condation.cms.api.eventbus.events.lifecycle.ServerReadyEvent;
import com.condation.cms.api.extensions.server.SiteProvisioningExtensionPoint;
import com.condation.cms.api.injector.Injector;
import com.condation.cms.api.site.Site;
import com.condation.cms.api.site.SiteActivationService;
import com.condation.cms.api.site.SiteService;
import com.condation.cms.api.utils.ServerUtil;
import com.condation.cms.core.configuration.SiteConfigurationContext;
import com.condation.cms.core.utils.MdcScope;
import com.condation.cms.core.utils.SiteUtil;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.jetty.server.Handler;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.handler.ContextHandlerCollection;
import org.eclipse.jetty.util.Callback;

@Slf4j
public final class VHostManager {

	private static final String LOCAL_SOURCE = "local";

	private final Injector injector;
	private final Server server;
	private final ContextHandlerCollection handlers;
	private final SiteConfigurationContext context;
	private final SiteActivationService activation;
	private final List<SiteProvisioningExtensionPoint> providers;
	private final List<VHost> hosts = new CopyOnWriteArrayList<>();

	public VHostManager(Injector injector, Server server, ContextHandlerCollection handlers,
			SiteConfigurationContext context, List<SiteProvisioningExtensionPoint> providers) {
		this.injector = injector;
		this.server = server;
		this.handlers = handlers;
		this.context = context;
		this.providers = providers;
		this.activation = injector.getInstance(SiteActivationService.class);
	}

	public List<VHost> hosts() {
		return List.copyOf(hosts);
	}

	public boolean registered(String id) {
		return hosts.stream().anyMatch(host -> host.id().equals(id));
	}

	public Map<String, String> discover() throws IOException {
		var sources = new TreeMap<String, String>();
		hosts.forEach(host -> sources.put(host.id(), LOCAL_SOURCE));
		activation.disabledSites().forEach(id -> sources.putIfAbsent(id, LOCAL_SOURCE));
		for (var site : SiteUtil.sitesStream().toList()) {
			sources.put(site.id(), LOCAL_SOURCE);
		}
		for (var provider : providers) {
			for (var id : provider.siteIds()) {
				sources.put(id, provider.source());
			}
		}
		return sources;
	}

	public void initialize() throws IOException {
		for (var site : SiteUtil.sitesStream().toList()) {
			MdcScope.forSite(site.id()).run(() -> {
				try {
					add(create(site));
				} catch (IOException e) {
					log.error("Failed to initialize {}", site.id(), e);
				}
			});
		}
		// During startup all site services must be available before handlers are built.
		hosts.forEach(host -> MdcScope.forSite(host.id()).run(() -> {
			try {
				handlers.addHandler(host.buildHttpHandler());
			} catch (Exception e) {
				log.error("Failed to build handler for {}", host.id(), e);
			}
		}));
	}

	private VHost create(SiteUtil.Site site) throws IOException {
		var host = new VHost(site.id(), site.basePath(), ServerUtil.getPath(Constants.Folders.MODULES),
				injector, server, context);
		try {
			host.startUpWarmup();
			host.init();
			return host;
		} catch (IOException | RuntimeException e) {
			discard(host);
			throw e;
		}
	}

	private void discard(VHost host) {
		host.shutdown();
		host.discardRegistration();
	}

	private void add(VHost host) {
		injector.getInstance(SiteService.class).add(new Site(host.getInjector()));
		hosts.add(host);
	}

	public void ready() {
		hosts.forEach(this::ready);
	}

	private void ready(VHost host) {
		var events = host.getInjector().getInstance(EventBus.class);
		events.publish(new HostReadyEvent(host.id()));
		events.publish(new ServerReadyEvent());
	}

	// Serialize registration and conflict checks. HTTP requests never take this lock.
	public synchronized void enable(String id) throws IOException {
		if (registered(id)) {
			activation.enable(id);
			return;
		}
		try {
			MdcScope.forSite(id).run(() -> {
				try {
					register(id);
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
			});
		} catch (UncheckedIOException e) {
			throw e.getCause();
		}
	}

	private SiteProvisioningExtensionPoint findProvider(String id) throws IOException {
		SiteProvisioningExtensionPoint provider = null;
		for (var candidate : providers) {
			if (candidate.siteIds().contains(id)) {
				if (provider != null) {
					throw new IOException("Multiple providers for site: " + id);
				}
				provider = candidate;
			}
		}
		return provider;
	}

	private void register(String id) throws IOException {
		var provider = findProvider(id);
		var preparation = provider == null ? null : provider.prepare(id);
		VHost host = null;
		Handler handler = null;
		try {
			var folders = preparation == null ? List.<Path>of() : preparation.folders();
			var site = SiteRegistration.validate(id, folders, hosts, context);
			host = create(site);
			handler = host.buildHttpHandler();
			// Jetty deployHandler updates routing but does not start a newly added bean.
			handler.setServer(server);
			handlers.addManaged(handler);
			if (preparation != null) {
				preparation.start();
			}
			var deployed = new Callback.Completable();
			handlers.deployHandler(handler, deployed);
			deployed.join();
			activation.enable(id);
			add(host);
		} catch (IOException | RuntimeException failure) {
			if (handler != null) {
				removeHandler(handler, failure);
			}
			if (host != null) {
				discard(host);
			}
			if (preparation != null) {
				preparation.rollback();
			}
			throw failure;
		}
		ready(host);
	}

	private void removeHandler(Handler handler, Exception failure) {
		if (handlers.getHandlers().contains(handler)) {
			try {
				var removed = new Callback.Completable();
				handlers.undeployHandler(handler, removed);
				removed.join();
			} catch (RuntimeException e) {
				failure.addSuppressed(e);
			}
		}
		if (handlers.contains(handler)) {
			handlers.removeBean(handler);
		}
	}
}
