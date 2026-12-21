package com.condation.cms.server;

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
import com.condation.cms.server.host.VHost;
import com.condation.cms.api.Constants;
import com.condation.cms.api.ServerProperties;
import com.condation.cms.api.eventbus.Event;
import com.condation.cms.api.eventbus.EventBus;
import com.condation.cms.api.eventbus.events.lifecycle.HostReadyEvent;
import com.condation.cms.api.eventbus.events.lifecycle.ReIndexHostEvent;
import com.condation.cms.api.eventbus.events.lifecycle.ReloadHostEvent;
import com.condation.cms.api.eventbus.events.lifecycle.ServerReadyEvent;
import com.condation.cms.api.eventbus.events.lifecycle.ServerShutdownInitiated;
import com.condation.cms.api.extensions.server.ServerHookSystemRegisterExtensionPoint;
import com.condation.cms.api.extensions.server.ServerLifecycleExtensionPoint;
import com.condation.cms.api.hooks.HookSystem;
import com.condation.cms.api.module.ServerModuleContext;
import com.condation.cms.api.site.Site;
import com.condation.cms.api.site.SiteService;
import com.condation.cms.api.utils.ServerUtil;
import com.condation.cms.core.configuration.ConfigurationFactory;
import com.condation.cms.core.utils.SiteUtil;
import com.condation.cms.api.site.SiteActivationService;
import com.condation.cms.core.utils.MdcScope;
import com.condation.modules.api.ModuleManager;
import com.condation.cms.api.injector.Injector;
import io.micrometer.core.instrument.MeterRegistry;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.jetty.compression.server.CompressionConfig;
import org.eclipse.jetty.compression.server.CompressionHandler;
import org.eclipse.jetty.http.HttpHeader;
import org.eclipse.jetty.http2.server.HTTP2CServerConnectionFactory;
import org.eclipse.jetty.server.CustomRequestLog;
import org.eclipse.jetty.server.HttpConfiguration;
import org.eclipse.jetty.server.HttpConnectionFactory;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.eclipse.jetty.server.Slf4jRequestLogWriter;
import org.eclipse.jetty.server.handler.ContextHandlerCollection;
import org.eclipse.jetty.server.handler.QoSHandler;
import org.eclipse.jetty.server.handler.ThreadLimitHandler;
import org.eclipse.jetty.util.thread.QueuedThreadPool;
import org.graalvm.polyglot.Engine;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;

/**
 *
 * @author t.marx
 */
@Slf4j
public class JettyServer implements AutoCloseable {

	private final Injector globalInjector;
	private Server server;

	private final EventBus serverEventBus;

	public JettyServer(Injector globalInjector) {
		this.globalInjector = globalInjector;
		serverEventBus = globalInjector.getInstance(Constants.DiScopes.SERVER, EventBus.class);
	}

	public List<String> siteIds() {
		return vhosts.stream().map(VHost::id).toList();
	}

	List<VHost> vhosts = new ArrayList<>();
	ContextHandlerCollection handlerCollection = new ContextHandlerCollection();

	public void fireServerEvent(Event event) {
		serverEventBus.publish(event);
	}

	public void reloadVHost(String vhost) {
		log.debug("try reloading " + vhost);
		vhosts.stream()
				.filter(host -> host.id().equals(vhost))
				.forEach(host -> {
					MdcScope.forSite(host.id()).run(() -> {
						try {
							host.reload();
						} catch (Exception e) {
							log.error("", e);
						}
					});
				});
	}

	public void reindexVHost(String vhost) {
		log.info("reindexing host {}", vhost);
		vhosts.stream()
				.filter(host -> host.id().equals(vhost))
				.forEach(host -> MdcScope.forSite(host.id()).run(host::reindex));
	}

	public void startup() throws IOException {
        
        // init metrics
        globalInjector.getInstance(MeterRegistry.class);

		var properties = globalInjector.getInstance(ServerProperties.class);
		var siteContext = ConfigurationFactory.siteConfigurationContext();
        
		// Read persisted state before any server module starts a checkout.
		globalInjector.getInstance(SiteActivationService.class);
		initServerModules();

        QueuedThreadPool threadPool = new QueuedThreadPool();
        threadPool.setName("cms-request-worker");
        threadPool.setVirtualThreadsExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server = new Server(threadPool);

		SiteUtil.sitesStream().forEach((site) -> {
			MdcScope.forSite(site.id()).run(() -> {
				try {
					var host = new VHost(site.id(), site.basePath(), ServerUtil.getPath(Constants.Folders.MODULES),
							globalInjector, server, siteContext);
					log.debug("warmup host {}", site.id());
					host.startUpWarmup();
					log.debug("init host {}", site.id());
					host.init();
					vhosts.add(host);
					globalInjector.getInstance(SiteService.class).add(new Site(host.getInjector()));
				} catch (IOException ex) {
					log.error(null, ex);
				}
			});
		});

		vhosts.forEach(host -> {
			MdcScope.forSite(host.id()).run(() -> {
				try {
					log.info("add virtual host : " + host.hostnames());
					var httpHandler = host.buildHttpHandler();
					handlerCollection.addHandler(httpHandler);
				} catch (Exception e) {
					log.error("", e);
				}
			});
		});

		serverEventBus.register(ServerShutdownInitiated.class, (event) -> {
			System.exit(0);
		});

		serverEventBus.register(ReloadHostEvent.class, (event) -> {
			reloadVHost(event.host());
		});

		serverEventBus.register(ReIndexHostEvent.class, (event) -> {
			reindexVHost(event.host());
		});

		Runtime.getRuntime().addShutdownHook(new Thread(() -> {
			log.debug("shutting down");

			var moduleManager = globalInjector.getInstance(Constants.DiScopes.SERVER, ModuleManager.class);
			moduleManager.extensions(ServerLifecycleExtensionPoint.class).forEach(ServerLifecycleExtensionPoint::stopped);

			vhosts.forEach(host -> {
				MdcScope.forSite(host.id()).run(() -> {
					try {
						log.debug("shutting down vhost : " + host.hostnames());
						host.shutdown();
					} catch (Exception e) {
						log.error("", e);
					}
				});
			});
//			scheduledExecutorService.shutdownNow();

			try {
				globalInjector.getInstance(Scheduler.class).shutdown();
			} catch (SchedulerException ex) {
				log.error("", ex);
			}
			globalInjector.getInstance(Engine.class).close(true);

			log.debug("exit");
		}));

		HttpConfiguration httpConfig = new HttpConfiguration();
		httpConfig.setSendServerVersion(false);
		httpConfig.setSendXPoweredBy(false);
		HttpConnectionFactory http11 = new HttpConnectionFactory(httpConfig);
		HTTP2CServerConnectionFactory h2c = new HTTP2CServerConnectionFactory(httpConfig);

		//QueuedThreadPool threadPool = new QueuedThreadPool(properties.performance().request_workers());
		server.setRequestLog(new CustomRequestLog(new Slf4jRequestLogWriter(), CustomRequestLog.EXTENDED_NCSA_FORMAT));

		ServerConnector connector = new ServerConnector(server, http11, h2c);
		connector.setPort(properties.serverPort());
		connector.setHost(properties.serverIp());

		server.addConnector(connector);

		CompressionHandler compressionHandler = new CompressionHandler(handlerCollection);
		CompressionConfig compressionConfig = CompressionConfig.builder()
				.compressIncludeMimeType("text/plain")
				.compressIncludeMimeType("text/html")
				.compressIncludeMimeType("text/css")
				.compressIncludeMimeType("application/javascript")
				.build();
		compressionHandler.putConfiguration("/*", compressionConfig);

		var apm = properties.apm();
		if (apm.enabled()) {
			log.info("enable application performance management");
			ThreadLimitHandler threadLimitHandler = new ThreadLimitHandler(HttpHeader.X_FORWARDED_FOR.asString());
			threadLimitHandler.setThreadLimit(apm.thread_limit());
			threadLimitHandler.setHandler(compressionHandler);

			QoSHandler qosHandler = new QoSHandler(threadLimitHandler);
			qosHandler.setMaxRequestCount(apm.max_requests());
			qosHandler.setMaxSuspend(apm.max_suspend());

			server.setHandler(qosHandler);
		} else {
			server.setHandler(compressionHandler);
		}

		try {
			server.start();

			vhosts.forEach(host -> {
				host.getInjector().getInstance(EventBus.class).publish(new HostReadyEvent(host.id()));
				host.getInjector().getInstance(EventBus.class).publish(new ServerReadyEvent());
			});
			System.out.println("cms startup successfully");
		} catch (Exception ex) {
			log.error(null, ex);
		}
	}

	private void initServerModules() {
		var moduleManager = globalInjector.getInstance("server", ModuleManager.class);
		moduleManager.initModules();
		List<String> activeModules = globalInjector.getInstance(ServerProperties.class).activeModules();
		activeModules.stream()
				.filter(module_id -> moduleManager.getModuleIds().contains(module_id))
				.forEach(module_id -> {
					try {
						log.debug("activate module {}", module_id);
						moduleManager.activateModule(module_id);
					} catch (IOException ex) {
						log.error(null, ex);
					}
				});
		var context = globalInjector.getInstance(ServerModuleContext.class);

		var hookSystem = globalInjector.getInstance("server", HookSystem.class);
		moduleManager.extensions(ServerHookSystemRegisterExtensionPoint.class).forEach(extensionPoint -> {
			extensionPoint.register(hookSystem);
			hookSystem.register(extensionPoint);
		});

		moduleManager.extensions(ServerLifecycleExtensionPoint.class).forEach(ServerLifecycleExtensionPoint::started);
	}

	@Override
	public void close() throws Exception {
		server.stop();
	}
}
