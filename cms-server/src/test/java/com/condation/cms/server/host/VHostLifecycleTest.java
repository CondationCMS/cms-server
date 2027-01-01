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

import com.condation.cms.api.eventbus.EventBus;
import com.condation.cms.api.content.ContentFormatRendererRegistry;
import com.condation.cms.api.feature.features.ContentFormatRendererRegistryFeature;
import com.condation.cms.api.extensions.MarkdownRendererProviderExtensionPoint;
import com.condation.cms.api.markdown.MarkdownRenderer;
import com.condation.cms.content.RenderContext;
import com.condation.cms.content.shortcodes.ShortCodeParser;
import com.condation.cms.content.shortcodes.ShortCodes;
import com.condation.cms.api.eventbus.events.lifecycle.HostStoppedEvent;
import com.condation.cms.api.injector.Binding;
import com.condation.cms.api.injector.Injector;
import com.condation.cms.api.module.SiteModuleContext;
import com.condation.cms.core.configuration.ConfigurationFactory;
import com.condation.cms.core.injector.DefaultInjector;
import com.condation.cms.core.serivce.ServiceRegistry;
import com.condation.cms.server.configs.ServerGlobalModule;
import com.condation.cms.server.configs.SiteModulesModule;
import com.condation.modules.api.ExtensionPoint;
import com.condation.modules.api.ManagerConfiguration;
import com.condation.modules.api.Module;
import com.condation.modules.api.ModuleDescription;
import com.condation.modules.api.ModuleManager;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import org.eclipse.jetty.server.Server;
import org.graalvm.polyglot.Engine;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import org.quartz.Scheduler;

import static com.condation.cms.api.content.ContentFormatRendererRegistry.MARKDOWN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * A VHost holds the site's Lucene index lock. A second VHost on the same folder can only be
 * created when the previous one released its FileDB, which makes leaked resources observable.
 */
@ResourceLock(Resources.SYSTEM_PROPERTIES)
class VHostLifecycleTest {

	@TempDir Path home;
	private String previousHome;
	private Injector injector;
	private Path site;
	private final List<VHost> created = new ArrayList<>();

	@BeforeEach
	void setUp() throws Exception {
		previousHome = System.getProperty("cms.home");
		assumeTrue(System.getenv("CMS_HOME") == null);
		System.setProperty("cms.home", home.toString());
		Files.writeString(home.resolve("server.toml"), "[server]\nport = 0\n[performance]\npool_enabled = false\n");
		Files.createDirectories(home.resolve("modules"));
		site = Files.createDirectories(home.resolve("hosts/folder"));
		injector = DefaultInjector.create(new ServerGlobalModule());
	}

	@AfterEach
	void tearDown() throws Exception {
		created.forEach(VHost::shutdown);
		ServiceRegistry.getInstance().removeSite("demo");
		injector.getInstance(Scheduler.class).shutdown();
		injector.getInstance(Engine.class).close(true);
		if (previousHome == null) {
			System.clearProperty("cms.home");
		} else {
			System.setProperty("cms.home", previousHome);
		}
	}

	private VHost create() throws java.io.IOException {
		return create(injector, null);
	}

	private VHost create(Injector global, ModuleManager modules) throws java.io.IOException {
		var host = new VHost("demo", site, home.resolve("modules"), global, new Server(),
				ConfigurationFactory.siteConfigurationContext()) {
			@Override
			protected SiteModulesModule siteModulesModule(Path modulesPath) {
				return modules == null ? super.siteModulesModule(modulesPath) : new SiteModulesModule(modulesPath) {
					@Override
					public ModuleManager moduleManager(Injector injector, SiteModuleContext context) {
						return modules;
					}
				};
			}
		};
		created.add(host);
		return host;
	}

	private Path indexLock() {
		return site.resolve("data/metadata/index/write.lock");
	}

	/** Global injector that fails once the site's index is open, i.e. after FileDB was created. */
	private Injector failingAfterIndexOpened() {
		var global = injector;
		return new Injector() {
			@Override
			public <T> Binding register(Class<T> type, Function<Injector, T> factory) {
				return global.register(type, factory);
			}

			@Override
			public <T> Binding register(String name, Class<T> type, Function<Injector, T> factory) {
				return global.register(name, type, factory);
			}

			@Override
			public <T> T getInstance(Class<T> type) {
				return getInstance("#name#", type);
			}

			@Override
			public <T> T getInstance(String name, Class<T> type) {
				if (Files.exists(indexLock())) {
					throw new IllegalStateException("injected failure");
				}
				return global.getInstance(name, type);
			}

			@Override
			public void initializeEager() {
				global.initializeEager();
			}
		};
	}

	private void validSite() throws Exception {
		Files.writeString(site.resolve("site.yaml"), "id: demo\nhostname: demo.test\n");
	}

	@Test
	void failedConstructorReleasesTheSiteIndex() throws Exception {
		validSite();
		var modules = new RecordingModuleManager();
		assertThatThrownBy(() -> create(failingAfterIndexOpened(), modules)).hasRootCauseMessage("injected failure");
		created.clear();

		assertThat(modules.closed).isTrue();
		create();
	}

	@Test
	void shutdownReleasesTheSiteIndexWhenStopListenerFails() throws Exception {
		validSite();
		var host = create();
		host.getInjector().getInstance(EventBus.class).register(HostStoppedEvent.class, _ -> {
			throw new IllegalStateException("listener");
		});
		host.shutdown();
		created.remove(host);

		create();
	}

	@Test
	void repeatedShutdownPublishesTheStopEventOnce() throws Exception {
		validSite();
		var host = create();
		var stops = new java.util.concurrent.atomic.AtomicInteger();
		host.getInjector().getInstance(EventBus.class).register(HostStoppedEvent.class, _ -> stops.incrementAndGet());

		host.shutdown();
		host.shutdown();
		created.remove(host);

		assertThat(stops).hasValue(1);
	}

	@Test
	void discoversSystemMarkdownAndHtmlAfterModuleActivation() throws Exception {
		validSite();
		var host = create();
		host.init();
		var registry = host.getInjector().getInstance(ContentFormatRendererRegistry.class);
		var source = "**hello**";
		assertThat(registry.getSupportedFormats()).contains(MARKDOWN, "html");
		assertThat(registry.getRenderer("html").render(source)).isEqualTo(source);
		assertThat(registry.getRenderer(MARKDOWN).render(source)).contains("<strong>hello</strong>");
		assertThat(host.getInjector().getInstance(SiteModuleContext.class)
				.get(ContentFormatRendererRegistryFeature.class).registry()).isSameAs(registry);

		var shortcodes = ShortCodes.builder(host.getInjector().getInstance(ShortCodeParser.class))
				.register("box", params -> params.get("_content").toString()).build();
		assertThat(shortcodes.replace("[[box render-markdown=true]]" + source + "[[/box]]"))
				.isEqualTo(registry.getRenderer(MARKDOWN).render(source));

		var previous = registry.getRenderer(MARKDOWN);
		host.shutdown();
		var restarted = create();
		restarted.init();
		var restartedRegistry = restarted.getInjector().getInstance(ContentFormatRendererRegistry.class);
		assertThat(restartedRegistry.getRenderer(MARKDOWN)).isNotSameAs(previous);
		assertThat(restarted.getInjector().getInstance(MarkdownRenderer.class).render(source))
				.isEqualTo(restartedRegistry.getRenderer(MARKDOWN).render(source));
	}

	@Test
	void shutdownClosesTheModuleManager() throws Exception {
		validSite();
		var modules = new RecordingModuleManager();
		var host = create(injector, modules);
		host.init();
		var renderer = host.getInjector().getInstance(MarkdownRenderer.class);
		new RenderContext(renderer, null, null).close();
		verify(renderer, never()).close();

		host.shutdown();
		host.shutdown();
		verify(renderer).close();
		created.remove(host);

		assertThat(modules.closed).isTrue();
	}

	private static final class RecordingModuleManager implements ModuleManager {

		private final AtomicBoolean closed = new AtomicBoolean();

		@Override
		public void close() {
			closed.set(true);
		}

		@Override
		public boolean activateModule(String id) {
			return false;
		}

		@Override
		public boolean deactivateModule(String id) {
			return false;
		}

		@Override
		public void initModules() {
			// Nothing to load: this fake only records whether the host closes it.
		}

		@Override
		public ModuleDescription description(String id) {
			return null;
		}

		@Override
		public <T extends ExtensionPoint> List<T> extensions(Class<T> type) {
			if (type == MarkdownRendererProviderExtensionPoint.class) {
				var provider = mock(MarkdownRendererProviderExtensionPoint.class);
				when(provider.getName()).thenReturn("system");
				var renderer = mock(MarkdownRenderer.class);
				when(provider.getRenderer()).thenReturn(renderer);
				return List.of(type.cast(provider));
			}
			return List.of();
		}

		@Override
		public Module module(String id) {
			return null;
		}

		@Override
		public ManagerConfiguration configuration() {
			return null;
		}

		@Override
		public List<String> getModuleIds() {
			return List.of();
		}
	}
}
