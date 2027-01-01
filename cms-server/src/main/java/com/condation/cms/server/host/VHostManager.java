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
import java.util.stream.Collectors;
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
	private final List<Entry> entries = new CopyOnWriteArrayList<>();

	/** A running host together with everything registered for it outside of its own injector. */
	private static final class Entry {
		private final String id;
		private final VHost host;
		private final Site site;
		private volatile Handler handler;

		private Entry(String id, VHost host, Site site) {
			this.id = id;
			this.host = host;
			this.site = site;
		}
	}

	/** Creates the VHost for a site; replaceable in tests. */
	interface HostFactory {
		HostFactory DEFAULT = (site, injector, server, context) -> new VHost(site.id(), site.basePath(),
				ServerUtil.getPath(Constants.Folders.MODULES), injector, server, context);

		VHost create(SiteUtil.Site site, Injector injector, Server server, SiteConfigurationContext context);
	}

	private final HostFactory factory;

	public VHostManager(Injector injector, Server server, ContextHandlerCollection handlers,
			SiteConfigurationContext context, List<SiteProvisioningExtensionPoint> providers) {
		this(injector, server, handlers, context, providers, HostFactory.DEFAULT);
	}

	VHostManager(Injector injector, Server server, ContextHandlerCollection handlers,
			SiteConfigurationContext context, List<SiteProvisioningExtensionPoint> providers, HostFactory factory) {
		this.factory = factory;
		this.injector = injector;
		this.server = server;
		this.handlers = handlers;
		this.context = context;
		this.providers = providers;
		this.activation = injector.getInstance(SiteActivationService.class);
	}

	public List<VHost> hosts() {
		return entries.stream().map(entry -> entry.host).toList();
	}

	public boolean registered(String id) {
		return find(id) != null;
	}

	private Entry find(String id) {
		return entries.stream().filter(entry -> entry.id.equals(id)).findFirst().orElse(null);
	}

	public Map<String, String> discover() throws IOException {
		var sources = new TreeMap<String, String>();
		entries.forEach(entry -> sources.put(entry.id, LOCAL_SOURCE));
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
		var sites = SiteUtil.sitesStream().toList();
		var counts = sites.stream().collect(Collectors.groupingBy(SiteUtil.Site::id, Collectors.counting()));
		for (var site : sites) {
			if (!startAtBoot(site, counts)) {
				continue;
			}
			MdcScope.forSite(site.id()).run(() -> {
				try {
					add(site.id(), create(site));
				} catch (IOException | RuntimeException e) {
					log.error("Failed to initialize {}", site.id(), e);
				}
			});
		}
		// During startup all site services must be available before handlers are built.
		entries.forEach(entry -> MdcScope.forSite(entry.id).run(() -> {
			try {
				var handler = entry.host.buildHttpHandler();
				handlers.addHandler(handler);
				entry.handler = handler;
			} catch (Exception e) {
				log.error("Failed to build handler for {}", entry.id, e);
				// Release it so a later "host enable" goes through the full registration again.
				unregister(entry);
			}
		}));
	}

	private boolean startAtBoot(SiteUtil.Site site, Map<String, Long> counts) {
		if (counts.get(site.id()) > 1) {
			// Two hosts with one ID would share jobs and service registrations.
			log.error("Duplicate site ID {} in {}; site is not started", site.id(), site.basePath());
			return false;
		}
		if (!activation.isEnabled(site.id())) {
			log.info("Site {} is disabled; not starting it", site.id());
			return false;
		}
		return true;
	}

	private VHost create(SiteUtil.Site site) throws IOException {
		var host = factory.create(site, injector, server, context);
		boolean initialized = false;
		try {
			host.startUpWarmup();
			host.init();
			initialized = true;
			return host;
		} finally {
			if (!initialized) {
				host.shutdown();
			}
		}
	}

	private Entry add(String id, VHost host) {
		var entry = new Entry(id, host, new Site(host.getInjector()));
		injector.getInstance(SiteService.class).add(entry.site);
		entries.add(entry);
		return entry;
	}

	private void unregister(Entry entry) {
		entries.remove(entry);
		injector.getInstance(SiteService.class).remove(entry.site);
		if (entry.handler != null) {
			removeHandler(entry.handler);
		}
		entry.host.shutdown();
	}

	public void ready() {
		entries.forEach(entry -> ready(entry.host));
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

	/**
	 * Persists the disabled state, then stops the host and releases its handler, modules,
	 * FileDB, jobs and services. A later {@link #enable(String)} registers it again.
	 */
	public synchronized void disable(String id) throws IOException {
		activation.disable(id);
		var entry = find(id);
		if (entry != null) {
			MdcScope.forSite(id).run(() -> unregister(entry));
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
		// A failing prepare() must undo its own work, see SiteProvisioningExtensionPoint.
		var preparation = provider == null ? null : provider.prepare(id);
		VHost host = null;
		Handler handler = null;
		try {
			var folders = preparation == null ? List.<Path>of() : preparation.folders();
			var site = SiteRegistration.validate(id, folders, hosts(), context);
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
			add(id, host).handler = handler;
		} catch (IOException | RuntimeException failure) {
			if (handler != null) {
				removeHandler(handler);
			}
			if (host != null) {
				host.shutdown();
			}
			if (preparation != null) {
				preparation.rollback();
			}
			throw failure;
		}
		ready(host);
	}

	private void removeHandler(Handler handler) {
		try {
			if (handlers.getHandlers().contains(handler)) {
				var removed = new Callback.Completable();
				handlers.undeployHandler(handler, removed);
				removed.join();
			}
			if (handlers.contains(handler)) {
				handlers.removeBean(handler);
			}
			if (handler.isStarted()) {
				handler.stop();
			}
		} catch (Exception e) {
			log.error("Failed to remove handler", e);
		}
	}
}
