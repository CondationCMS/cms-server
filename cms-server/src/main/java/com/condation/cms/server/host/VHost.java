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
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.eclipse.jetty.http.pathmap.PathSpec;
import org.eclipse.jetty.server.Handler;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.handler.ContextHandler;
import org.eclipse.jetty.server.handler.ContextHandlerCollection;
import org.eclipse.jetty.server.handler.PathMappingsHandler;
import org.eclipse.jetty.server.handler.ResourceHandler;
import org.eclipse.jetty.websocket.server.WebSocketUpgradeHandler;
import com.condation.cms.api.SiteProperties;
import com.condation.cms.api.extensions.RealtimeExtensionPoint;
import com.condation.cms.api.cache.CacheManager;
import com.condation.cms.api.configuration.Configuration;
import com.condation.cms.api.configuration.configs.ServerConfiguration;
import com.condation.cms.api.configuration.configs.SiteConfiguration;
import com.condation.cms.api.content.ContentParser;
import com.condation.cms.api.eventbus.EventBus;
import com.condation.cms.api.eventbus.EventListener;
import com.condation.cms.api.eventbus.events.ConfigurationReloadEvent;
import com.condation.cms.api.eventbus.events.InvalidateContentCacheEvent;
import com.condation.cms.api.eventbus.events.InvalidateMediaCache;
import com.condation.cms.api.eventbus.events.InvalidateTemplateCacheEvent;
import com.condation.cms.api.eventbus.events.lifecycle.HostReloadedEvent;
import com.condation.cms.api.eventbus.events.lifecycle.HostStoppedEvent;
import com.condation.cms.api.feature.features.ThemeFeature;
import com.condation.cms.api.injector.Injector;
import com.condation.cms.api.module.SiteModuleContext;
import com.condation.cms.api.template.TemplateEngine;
import com.condation.cms.api.theme.Theme;
import com.condation.cms.core.utils.SiteUtil;
import com.condation.cms.core.scheduler.SiteCronJobScheduler;
import com.condation.cms.core.serivce.ServiceRegistry;
import com.condation.cms.core.configuration.ConfigManagement;
import com.condation.cms.core.configuration.SiteConfigurationContext;
import com.condation.cms.core.injector.DefaultInjector;
import com.condation.cms.filesystem.FileDB;
import com.condation.cms.media.MediaManager;
import com.condation.cms.media.SiteMediaManager;
import com.condation.cms.media.ThemeMediaManager;
import com.condation.cms.request.RequestContextFactory;
import com.condation.cms.server.FileFolderPathResource;
import com.condation.cms.server.configs.SiteModulesModule;
import com.condation.cms.server.configs.SiteContentFormatRenderers;
import com.condation.cms.server.configs.SiteConfigInitializer;
import com.condation.cms.server.configs.SiteGlobalModule;
import com.condation.cms.server.configs.SiteHandlerModule;
import com.condation.cms.server.configs.SiteModule;
import com.condation.cms.server.configs.ThemeModule;
import com.condation.cms.server.filter.CreateRequestContextFilter;
import com.condation.cms.server.filter.InitRequestContextFilter;
import com.condation.cms.server.filter.PooledRequestContextFilter;
import com.condation.cms.server.filter.RequestLoggingFilter;
import com.condation.cms.server.filter.PreviewFilter;
import com.condation.cms.api.site.SiteActivationService;
import com.condation.cms.server.filter.SiteActivationHandler;
import com.condation.cms.server.handler.StaticFileHandler;
import com.condation.cms.server.handler.auth.JettyAuthenticationHandler;
import com.condation.cms.server.handler.content.JettyCollectionHandler;
import com.condation.cms.server.handler.content.JettyContentHandler;
import com.condation.cms.server.handler.content.JettyTaxonomyHandler;
import com.condation.cms.server.handler.content.JettyViewHandler;
import com.condation.cms.server.handler.extensions.JettyHttpHandlerExtensionHandler;
import com.condation.cms.server.handler.http.RoutesHandler;
import com.condation.cms.server.handler.media.JettyMediaHandler;
import com.condation.cms.server.handler.module.JettyModuleHandler;
import com.condation.cms.server.realtime.JettySseEndpointHandler;
import com.condation.cms.server.realtime.JettyWebSocketCreator;
import com.condation.cms.server.realtime.RealtimeEndpointScanner;
import com.condation.modules.api.ModuleManager;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import com.condation.cms.server.filter.metrics.PipelineRequestMetricsFilter;
import com.condation.cms.server.filter.metrics.RequestMetricsFilter;
import com.condation.cms.server.handler.WellKnownHandler;
import io.micrometer.core.instrument.MeterRegistry;

/**
 *
 * @author t.marx
 */
@Slf4j
public class VHost {

    private final String siteId;
    private final Path hostBase;
    private final Server server;

    @Getter
    private Handler hostHandler;

    @Getter
    protected Injector injector;

    private final Configuration configuration = new Configuration();

    private final AtomicBoolean released = new AtomicBoolean();
    private volatile boolean constructed;

    List<String> requiredDirs = List.of("content", "assets", "public");

    public VHost(final String siteId, final Path hostBase, Path modulesPath, Injector globalInjector, Server server) {
        this(siteId, hostBase, modulesPath, globalInjector, server, null);
    }

    public VHost(final String siteId, final Path hostBase, Path modulesPath, Injector globalInjector, Server server,
            SiteConfigurationContext siteContext) {
        this.siteId = siteId;
        this.hostBase = hostBase;
        this.server = server;

        this.injector = DefaultInjector.create(globalInjector, new SiteGlobalModule(),
                new SiteModule(siteId, hostBase, this.configuration, siteContext),
                siteModulesModule(modulesPath),
                new SiteHandlerModule(),
                new ThemeModule());

        try {
            injector.getInstance(ConfigManagement.class).initConfiguration(configuration);
            injector.getInstance(SiteConfigInitializer.class).init();
        } catch (RuntimeException e) {
            release();
            throw e;
        }
        constructed = true;
    }

    /** Called from the constructor; must not depend on subclass state. */
    protected SiteModulesModule siteModulesModule(Path modulesPath) {
        return new SiteModulesModule(modulesPath);
    }

    Path basePath() {
        return hostBase;
    }

    public String id() {
        return injector.getInstance(Configuration.class).get(SiteConfiguration.class).siteProperties().id();
    }

    /**
     * Stops the host and releases everything it holds: modules, FileDB (index, watchers,
     * executors), scheduled jobs and registered services. Safe to call more than once.
     */
    public void shutdown() {
        if (released.get()) {
            return;
        }
        if (constructed) {
            run("publish stop event", () -> injector.getInstance(EventBus.class)
                    .syncPublish(new HostStoppedEvent(siteId)));
        }
        release();
    }

    // Each step runs on its own so one failure cannot keep the remaining resources open.
    // Renderers may need their module during close. Modules may still use FileDB while deactivating.
    private void release() {
        if (released.getAndSet(true)) {
            return;
        }
        close("content renderers", () -> injector.getInstance(SiteContentFormatRenderers.class));
        close("modules", () -> injector.getInstance(ModuleManager.class));
        close("FileDB", () -> injector.getInstance(FileDB.class));
        run("remove jobs", () -> injector.getInstance(SiteCronJobScheduler.class).unscheduleAll());
        ServiceRegistry.getInstance().removeSite(siteId);
    }

    private void run(String step, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException e) {
            log.error("Failed to {} for {}", step, siteId, e);
        }
    }

    private void close(String resource, Supplier<? extends AutoCloseable> lookup) {
        try {
            lookup.get().close();
        } catch (Exception e) {
            log.error("Failed to close {} for {}", resource, siteId, e);
        }
    }

    public void reload() {
        log.trace("reload theme");

        try {
            injector.getInstance(ConfigManagement.class).reload();

            var theme = this.injector.getInstance(Theme.class);

            this.injector.getInstance(SiteMediaManager.class).reloadTheme(theme);

            this.injector.getInstance(ThemeMediaManager.class).reloadTheme(theme);

            ResourceHandler themeAssetsHandler = this.injector.getInstance("theme.assets", ResourceHandler.class);
            themeAssetsHandler.stop();
            themeAssetsHandler.setBaseResource(new FileFolderPathResource(theme.assetsPath()));
            themeAssetsHandler.start();

            this.injector.getInstance(TemplateEngine.class).updateTheme(theme);
            this.injector.getInstance(SiteModuleContext.class).get(ThemeFeature.class).updateTheme(theme);

            injector.getInstance(EventBus.class).syncPublish(new HostReloadedEvent(id()));
        } catch (Exception e) {
            log.error("", e);
        }
    }

    public void reindex() {
        try {
            injector.getInstance(ConfigManagement.class).reload();
            injector.getInstance(FileDB.class).reindex();
            log.info("reindex of host {} completed", id());
        } catch (Exception e) {
            log.error("reindex of host {} failed", id(), e);
        }
    }

    public List<String> hostnames() {
        return injector.getInstance(SiteProperties.class).hostnames();
    }

    public void startUpWarmup() {
        injector.initializeEager();
    }

    public void init() throws IOException {

        // create required folders
        for (String dir : requiredDirs) {
            Path path = hostBase.resolve(dir);
            if (!Files.exists(path)) {
                Files.createDirectories(path);
            }
        }

        var moduleManager = injector.getInstance(ModuleManager.class);
        moduleManager.initModules();
        for (String moduleId : getActiveModules().stream().distinct().toList()) {
            if (!moduleManager.getModuleIds().contains(moduleId)) {
                if (server.isStarted()) {
                    throw new IOException("Missing module: " + moduleId);
                }
                continue;
            }
            try {
                moduleManager.activateModule(moduleId);
            } catch (IOException ex) {
                if (server.isStarted()) {
                    throw new IOException("Cannot activate module: " + moduleId, ex);
                }
                log.error("Cannot activate module {}", moduleId, ex);
            }
        }

        injector.getInstance(SiteContentFormatRenderers.class).initialize(injector.getInstance(SiteProperties.class), moduleManager);

        injector.getInstance(EventBus.class).register(InvalidateContentCacheEvent.class, (EventListener<InvalidateContentCacheEvent>) (InvalidateContentCacheEvent event) -> {
            log.debug("invalidate content cache");
            injector.getInstance(ContentParser.class).clearCache();
            injector.getInstance(CacheManager.class).get(Constants.CacheNames.RESPONSE).ifPresent(cache -> cache.invalidate());
            injector.getInstance(CacheManager.class).get(Constants.CacheNames.MARKDOWN).ifPresent(cache -> cache.invalidate());
        });
        injector.getInstance(EventBus.class).register(InvalidateTemplateCacheEvent.class, (EventListener<InvalidateTemplateCacheEvent>) (InvalidateTemplateCacheEvent event) -> {
            log.debug("invalidate template cache");
            injector.getInstance(TemplateEngine.class).invalidateCache();
        });

        Initializer initializer = new Initializer(this);
        initializer.initServices();
    }

    protected List<String> getActiveModules() {
        return SiteUtil.getActiveModules(
                injector.getInstance(SiteProperties.class),
                injector.getInstance(Theme.class)
        );
    }

    public Handler buildHttpHandler() {

		var previewFilter = injector.getInstance(PreviewFilter.class);
		
        var rootSequence = createRootSequence (previewFilter);
		
		PathMappingsHandler pathMappingsHandler = new PathMappingsHandler();
		
		pathMappingsHandler.addMapping(
				PathSpec.from("/"),
				rootSequence);
		
		log.debug("create assets handler for site");
        ResourceHandler assetsHandler = injector.getInstance("site.assets", ResourceHandler.class);
		
        pathMappingsHandler.addMapping(
                PathSpec.from("/assets/*"),
                instrument("assets", assetsHandler));

        var assetsMediaManager = this.injector.getInstance(SiteMediaManager.class);
        injector.getInstance(EventBus.class).register(ConfigurationReloadEvent.class, assetsMediaManager);
        injector.getInstance(EventBus.class).register(InvalidateMediaCache.class, (event) -> {
            if (event.mediaPath() != null) {
                assetsMediaManager.deleteTempFile(event.mediaPath());
            } else {
                assetsMediaManager.clearTempDirectory();
            }
        });
        final JettyMediaHandler mediaHandler = this.injector.getInstance("site.media", JettyMediaHandler.class);

        var siteMediaHandlerSequence = new Handler.Sequence(
                previewFilter,
                mediaHandler
        );
        pathMappingsHandler.addMapping(
                PathSpec.from("/media/*"),
                requestContextFilter(
						instrument("media", siteMediaHandlerSequence), 
						injector
				)
        );

        pathMappingsHandler.addMapping(
                PathSpec.from("/" + JettyModuleHandler.PATH + "/*"),
                requestContextFilter(
						instrument("modules", createModuleHandler()), 
						injector
				)
        );

        pathMappingsHandler.addMapping(
                PathSpec.from("/" + JettyHttpHandlerExtensionHandler.PATH + "/*"),
                requestContextFilter(
						instrument("extensions", createExtensionHandler()), 
						injector
				)
        );

        var realtimeEndpoints = new RealtimeEndpointScanner()
                .scan(injector.getInstance(ModuleManager.class).extensions(RealtimeExtensionPoint.class));
        log.debug("Registered realtime endpoints for {}: {}", siteId,
                realtimeEndpoints.stream().map(endpoint -> endpoint.transport() + " " + endpoint.path()).toList());
        var ssePipeline = new Handler.Sequence(
                injector.getInstance(JettyAuthenticationHandler.class),
                injector.getInstance(InitRequestContextFilter.class),
                instrument("sse", new JettySseEndpointHandler(realtimeEndpoints)));
        var sseHandler = requestContextFilter(ssePipeline, injector);
        pathMappingsHandler.addMapping(PathSpec.from("/events"), sseHandler);
        pathMappingsHandler.addMapping(PathSpec.from("/events/*"), sseHandler);

        Handler webSocketNotFound = new Handler.Abstract() {
            @Override
            public boolean handle(org.eclipse.jetty.server.Request request,
                    org.eclipse.jetty.server.Response response,
                    org.eclipse.jetty.util.Callback callback) {
                org.eclipse.jetty.server.Response.writeError(request, response, callback, 404);
                return true;
            }
        };
        pathMappingsHandler.addMapping(PathSpec.from("/ws"), webSocketNotFound);
        pathMappingsHandler.addMapping(PathSpec.from("/ws/*"), webSocketNotFound);

        ContextHandler defaultContextHandler = new ContextHandler(
                pathMappingsHandler,
                injector.getInstance(SiteProperties.class).contextPath()
        );
        var webSocketCreator = new JettyWebSocketCreator(realtimeEndpoints);
        var webSocketUpgradeHandler = WebSocketUpgradeHandler.from(server, defaultContextHandler,
                container -> realtimeEndpoints.stream()
                        .filter(endpoint -> endpoint.transport() == com.condation.cms.api.realtime.RealtimeTransport.WEBSOCKET)
                        .forEach(endpoint -> container.addMapping(endpoint.path(), webSocketCreator)));
        var webSocketPipeline = requestContextFilter(
                new Handler.Sequence(
                        injector.getInstance(JettyAuthenticationHandler.class),
                        injector.getInstance(InitRequestContextFilter.class),
                        webSocketUpgradeHandler),
                injector);
        var activation = injector.getInstance(SiteActivationService.class);
        defaultContextHandler.setHandler(new SiteActivationHandler(
                new Handler.Sequence(webSocketPipeline, pathMappingsHandler), siteId, activation));
        defaultContextHandler.setVirtualHosts(injector.getInstance(SiteProperties.class).hostnames());

        ContextHandlerCollection contextCollection = new ContextHandlerCollection(
                defaultContextHandler
        );

        if (!injector.getInstance(Theme.class).empty()) {
            var themeContextHandler = themeContextHandler(activation);
            themeContextHandler.setVirtualHosts(injector.getInstance(SiteProperties.class).hostnames());
            contextCollection.addHandler(themeContextHandler);
        }

        RequestLoggingFilter logContextHandler = new RequestLoggingFilter(contextCollection, injector.getInstance(SiteProperties.class));

        hostHandler = logContextHandler;

        return new RequestMetricsFilter(hostHandler, siteId, injector.getInstance(MeterRegistry.class));
    }

    private Handler createExtensionHandler() {
        var authHandler = injector.getInstance(JettyAuthenticationHandler.class);
        var initContextHandler = injector.getInstance(InitRequestContextFilter.class);
        var extensionHandler = injector.getInstance(JettyHttpHandlerExtensionHandler.class);
        var handlerSequence = new Handler.Sequence(
                authHandler,
                initContextHandler,
                extensionHandler
        );
        return handlerSequence;
    }

    private Handler createModuleHandler() {
        var authHandler = injector.getInstance(JettyAuthenticationHandler.class);
        var initContextHandler = injector.getInstance(InitRequestContextFilter.class);
        var modulehandler = injector.getInstance(JettyModuleHandler.class);
        var handlerSequence = new Handler.Sequence(
                authHandler,
                initContextHandler,
                modulehandler
        );
        return handlerSequence;
    }

    private Handler.Wrapper requestContextFilter(Handler handler, Injector injector) {
        var performance = injector.getInstance(Configuration.class).get(ServerConfiguration.class).serverProperties().performance();
        if (performance.pool_enabled()) {
            return new PooledRequestContextFilter(handler, injector.getInstance(RequestContextFactory.class), performance);
        }
        return new CreateRequestContextFilter(handler, injector.getInstance(RequestContextFactory.class));
    }

    private String appendContextIfNeeded(final String path) {
        var contextPath = injector.getInstance(SiteProperties.class).contextPath();

        if ("/".equals(contextPath)) {
            return path;
        }

        return contextPath + path;
    }

    private ContextHandler themeContextHandler(SiteActivationService activation) {
        final MediaManager themeAssetsMediaManager = this.injector.getInstance(ThemeMediaManager.class);
        injector.getInstance(EventBus.class).register(ConfigurationReloadEvent.class, themeAssetsMediaManager);
        JettyMediaHandler mediaHandler = this.injector.getInstance("theme.media", JettyMediaHandler.class);
        ResourceHandler assetsHandler = this.injector.getInstance("theme.assets", ResourceHandler.class);

        PathMappingsHandler pathMappingsHandler = new PathMappingsHandler();
        pathMappingsHandler.addMapping(
                PathSpec.from("/assets/*"),
                instrument("theme-assets", assetsHandler)
        );
        pathMappingsHandler.addMapping(
                PathSpec.from("/media/*"),
                instrument("theme-media", mediaHandler)
        );

        return new ContextHandler(new SiteActivationHandler(pathMappingsHandler, siteId, activation),
                appendContextIfNeeded("/theme"));
    }

    private Handler instrument(String pipeline, Handler handler) {
        return new PipelineRequestMetricsFilter(handler, siteId, injector.getInstance(MeterRegistry.class),
                pipeline);
    }

	private Handler createRootSequence(PreviewFilter previewFilter) {
		Handler contentHandler = null;

        contentHandler = injector.getInstance(JettyContentHandler.class);

        var taxonomyHandler = injector.getInstance(JettyTaxonomyHandler.class);
        var collectionHandler = injector.getInstance(JettyCollectionHandler.class);
        var viewHandler = injector.getInstance(JettyViewHandler.class);
        var routesHandler = injector.getInstance(RoutesHandler.class);
        var authHandler = injector.getInstance(JettyAuthenticationHandler.class);
        var initContextHandler = injector.getInstance(InitRequestContextFilter.class);

        var publicHandler = injector.getInstance("site.public", StaticFileHandler.class);
        var publicHandlerList = new ArrayList<Handler>();
        publicHandlerList.add(publicHandler);
        if (!injector.getInstance(Theme.class).empty()) {
            var themePublicHandler = injector.getInstance("theme.public", StaticFileHandler.class);
            publicHandlerList.add(themePublicHandler);
        }

        var publicHandlerSequence = new Handler.Sequence(publicHandlerList);

        var defaultHandlerSequence = new Handler.Sequence(
                authHandler,
                previewFilter,
                viewHandler,
                taxonomyHandler,
                collectionHandler,
                contentHandler
        );

        Handler.Sequence rootSequence = new Handler.Sequence();
		rootSequence.addHandler(
			instrument("well-known", injector.getInstance(WellKnownHandler.class))
		);
		rootSequence.addHandler(
			instrument("public", publicHandlerSequence)
		);
		var contextualSequence = new Handler.Sequence(
				initContextHandler,
				instrument("routes", routesHandler), 
				instrument("content", defaultHandlerSequence)
		);
		rootSequence.addHandler(
			requestContextFilter(contextualSequence, injector)
		);
		
		return rootSequence;
	}
}
