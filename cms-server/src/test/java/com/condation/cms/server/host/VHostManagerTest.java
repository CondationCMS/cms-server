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
import com.condation.cms.api.injector.Injector;
import com.condation.cms.api.site.SiteActivationService;
import com.condation.cms.api.site.SiteService;
import com.condation.cms.api.utils.ServerUtil;
import com.condation.cms.core.configuration.ConfigurationFactory;
import com.condation.cms.core.injector.DefaultInjector;
import com.condation.cms.server.configs.ServerGlobalModule;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.eclipse.jetty.server.Handler;
import org.eclipse.jetty.server.LocalConnector;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.handler.ContextHandlerCollection;
import org.graalvm.polyglot.Engine;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import org.quartz.Scheduler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

@ResourceLock(Resources.SYSTEM_PROPERTIES)
class VHostManagerTest {

	private static final String REQUEST = "GET /assets/style.css HTTP/1.1\r\nHost: demo.test\r\nConnection: close\r\n\r\n";

	@TempDir Path home;
	private String previousHome;
	private Injector injector;
	private Server server;
	private LocalConnector connector;
	private ContextHandlerCollection handlers;
	private VHostManager hosts;

	@BeforeEach
	void setUp() throws Exception {
		previousHome = System.getProperty("cms.home");
		assumeTrue(System.getenv("CMS_HOME") == null);
		System.setProperty("cms.home", home.toString());
		Files.writeString(home.resolve("server.toml"), "[server]\nport = 0\n[performance]\npool_enabled = false\n");
		Files.createDirectories(home.resolve("modules"));
		injector = DefaultInjector.create(new ServerGlobalModule());
		server = new Server();
		connector = new LocalConnector(server);
		server.addConnector(connector);
		handlers = new ContextHandlerCollection(true);
		server.setHandler(handlers);
	}

	@AfterEach
	void tearDown() throws Exception {
		server.stop();
		if (hosts != null) {
			hosts.hosts().forEach(VHost::shutdown);
		}
		injector.getInstance(Scheduler.class).shutdown();
		injector.getInstance(Engine.class).close(true);
		if (previousHome == null) {
			System.clearProperty("cms.home");
		} else {
			System.setProperty("cms.home", previousHome);
		}
	}

	private VHostManager manager(VHostManager.HostFactory factory) throws Exception {
		hosts = new VHostManager(injector, server, handlers, ConfigurationFactory.siteConfigurationContext(),
				List.of(), factory);
		return hosts;
	}

	private VHostManager manager() throws Exception {
		return manager(VHostManager.HostFactory.DEFAULT);
	}

	private Path site(String folder, String id) throws Exception {
		var site = Files.createDirectories(home.resolve("hosts").resolve(folder));
		Files.writeString(site.resolve("site.yaml"), "id: " + id + "\nhostname: " + id + ".test\n");
		Files.writeString(Files.createDirectories(site.resolve("assets")).resolve("style.css"), "body{}");
		return site;
	}

	private SiteActivationService activation() {
		return injector.getInstance(SiteActivationService.class);
	}

	@Test
	void disableStopsTheHostAndEnableStartsItAgain() throws Exception {
		var manager = manager();
		manager.initialize();
		server.start();
		site("folder", "demo");

		for (int i = 0; i < 3; i++) {
			manager.enable("demo");
			assertThat(connector.getResponse(REQUEST)).startsWith("HTTP/1.1 200");

			manager.disable("demo");
			assertThat(activation().isEnabled("demo")).isFalse();
			assertThat(manager.registered("demo")).isFalse();
			assertThat(handlers.getHandlers()).isEmpty();
			assertThat(injector.getInstance(SiteService.class).sites()).isEmpty();
		}
	}

	@Test
	void disabledSitesAreNotStartedAtBoot() throws Exception {
		site("folder", "demo");
		activation().disable("demo");

		var manager = manager();
		manager.initialize();

		assertThat(manager.hosts()).isEmpty();
		assertThat(handlers.getHandlers()).isEmpty();
	}

	@Test
	void duplicateSiteIdsAreNotStartedAtBoot() throws Exception {
		site("first", "demo");
		site("second", "demo");

		var manager = manager();
		manager.initialize();

		assertThat(manager.hosts()).isEmpty();
	}

	@Test
	void linkageErrorDuringInitializationReleasesHostForRetry() throws Exception {
		site("folder", "demo");
		var failure = new LinkageError("Missing renderer dependency");
		var fail = new AtomicBoolean(true);
		var manager = manager((site, injector, server, context) -> new VHost(site.id(), site.basePath(),
				ServerUtil.getPath(Constants.Folders.MODULES), injector, server, context) {
			@Override
			public void init() throws java.io.IOException {
				super.init();
				if (fail.getAndSet(false)) {
					throw failure;
				}
			}
		});

		assertThatThrownBy(manager::initialize).isSameAs(failure);
		assertThat(manager.hosts()).isEmpty();
		assertThat(injector.getInstance(SiteService.class).sites()).isEmpty();

		manager.initialize();
		server.start();
		assertThat(connector.getResponse(REQUEST)).startsWith("HTTP/1.1 200");
	}

	@Test
	void hostWhoseHandlerFailsAtBootIsReleasedAndCanBeEnabledLater() throws Exception {
		site("folder", "demo");
		var fail = new AtomicBoolean(true);
		var manager = manager((site, injector, server, context) -> new VHost(site.id(), site.basePath(),
				ServerUtil.getPath(Constants.Folders.MODULES), injector, server, context) {
			@Override
			public Handler buildHttpHandler() {
				if (fail.getAndSet(false)) {
					throw new IllegalStateException("injected failure");
				}
				return super.buildHttpHandler();
			}
		});
		manager.initialize();
		server.start();

		assertThat(manager.registered("demo")).isFalse();
		assertThat(injector.getInstance(SiteService.class).sites()).isEmpty();

		manager.enable("demo");
		assertThat(connector.getResponse(REQUEST)).startsWith("HTTP/1.1 200");
	}

	@Test
	void missingFolderOfRunningHostDoesNotBlockOtherSites() throws Exception {
		// Windows can lock the running host's directory. Report a missing path only for conflict checks.
		var manager = manager((site, injector, server, context) -> {
			if (!"demo".equals(site.id())) {
				return VHostManager.HostFactory.DEFAULT.create(site, injector, server, context);
			}
			return new VHost(site.id(), site.basePath(), ServerUtil.getPath(Constants.Folders.MODULES),
					injector, server, context) {
				@Override
				Path basePath() {
					return home.resolve("missing");
				}
			};
		});
		manager.initialize();
		server.start();
		site("folder", "demo");
		manager.enable("demo");

		site("other", "other");
		manager.enable("other");

		assertThat(manager.registered("demo")).isTrue();
		assertThat(manager.registered("other")).isTrue();
	}
}
