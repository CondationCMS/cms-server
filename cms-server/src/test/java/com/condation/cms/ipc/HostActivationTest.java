package com.condation.cms.ipc;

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
import com.condation.cms.api.IPCProperties;
import com.condation.cms.api.eventbus.EventBus;
import com.condation.cms.api.eventbus.events.RepoCheckoutEvent;
import com.condation.cms.api.eventbus.events.lifecycle.HostDisabledEvent;
import com.condation.cms.api.site.SiteActivationService;
import com.condation.cms.api.site.SiteService;
import com.condation.cms.core.configuration.ConfigurationFactory;
import com.condation.cms.core.serivce.ServiceRegistry;
import com.condation.cms.server.host.VHostManager;
import org.eclipse.jetty.server.LocalConnector;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.handler.ContextHandlerCollection;
import org.graalvm.polyglot.Engine;
import org.quartz.Scheduler;
import com.condation.cms.cli.commands.HostCommands;
import com.condation.cms.core.injector.DefaultInjector;
import com.condation.cms.server.JettyServer;
import com.condation.cms.server.configs.ServerGlobalModule;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import picocli.CommandLine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

@ResourceLock(Resources.SYSTEM_PROPERTIES)
class HostActivationTest {

	@TempDir Path home;
	private String previousHome;

	@BeforeEach
	void setHome() {
		previousHome = System.getProperty("cms.home");
		assumeTrue(System.getenv("CMS_HOME") == null);
		System.setProperty("cms.home", home.toString());
	}

	@AfterEach
	void restoreHome() {
		if (previousHome == null) {
			System.clearProperty("cms.home");
		} else {
			System.setProperty("cms.home", previousHome);
		}
	}

	@Test
	void offlineCliResolvesSiteIdAndPersistsAcrossCommands() throws Exception {
		var site = Files.createDirectories(home.resolve("hosts/folder"));
		Files.writeString(site.resolve("site.yaml"), "id: example\n");
		var cli = new CommandLine(new HostCommands());
		var output = new StringWriter();
		cli.setOut(new PrintWriter(output, true));
		cli.setErr(new PrintWriter(output, true));
		assertThat(cli.execute("disable", "folder")).isEqualTo(1);
		assertThat(cli.execute("disable", "example")).isZero();
		assertThat(cli.execute("list")).isZero();
		assertThat(cli.execute("enable", "example")).isZero();
		assertThat(cli.execute("status", "example")).isZero();
		assertThat(output.toString().lines().toList()).containsExactly("Unknown site: folder",
				"example\tdisabled", "example\tdisabled", "example\tenabled", "example\tenabled");
	}

	@Test
	void registersNewSiteOnRunningJettyAndRejectsConflicts() throws Exception {
		Files.writeString(home.resolve("server.toml"), """
				[server]
				port = 0
				ip = "127.0.0.1"
				[performance]
				pool_enabled = false
				""");
		Files.createDirectories(home.resolve("modules"));
		var injector = DefaultInjector.create(new ServerGlobalModule());
		var server = new Server();
		var connector = new LocalConnector(server);
		server.addConnector(connector);
		var handlers = new ContextHandlerCollection(true);
		server.setHandler(handlers);
		var hosts = new VHostManager(injector, server, handlers, ConfigurationFactory.siteConfigurationContext(), List.of());
		var control = new HostControl(injector.getInstance(SiteActivationService.class), hosts);
		try {
			hosts.initialize();
			server.start();
			var site = Files.createDirectories(home.resolve("hosts/folder"));
			Files.writeString(site.resolve("site.toml"), "id='demo'\nhostname=['demo.test']\nlanguage='en'\n");
			Files.writeString(Files.createDirectories(site.resolve("assets")).resolve("style.css"), "body{}");
			assertThat(control.execute(new Command("list_hosts")).message()).isEqualTo("demo\tunregistered\tlocal");
			var status = new Command("status_host").setHeader("host", "demo");
			assertThat(control.execute(status)).isEqualTo(IPCResponse.ok("demo\tunregistered"));
			var enable = new Command("enable_host").setHeader("host", "demo");
			assertThat(control.execute(enable)).isEqualTo(IPCResponse.ok("demo\tenabled"));
			assertThat(control.execute(enable)).isEqualTo(IPCResponse.ok("demo\tenabled"));
			assertThat(control.execute(status)).isEqualTo(IPCResponse.ok("demo\tenabled"));
			assertThat(handlers.getHandlers()).hasSize(1);
			assertThat(injector.getInstance(SiteService.class).sites()).hasSize(1);
			var other = Files.createDirectories(home.resolve("hosts/four"));
			Files.writeString(other.resolve("site.yaml"), "id: four\nhostname: DEMO.test\n");
			var conflict = control.execute(new Command("enable_host").setHeader("host", "four"));
			assertThat(conflict.success()).isFalse();
			assertThat(conflict.message()).contains("already in use");
			var register = new Command("enable_host").setHeader("host", "four");
			Files.writeString(other.resolve("site.yaml"), "id: four\nhostname: four.test\ntheme: missing\n");
			assertThat(control.execute(register).message()).contains("Missing theme");
			Files.writeString(other.resolve("site.yaml"), "id: four\nhostname: four.test\nmodules:\n  active: [missing]\n");
			assertThat(control.execute(register).message()).contains("Missing module");
			assertThat(handlers.getHandlers()).hasSize(1);
			assertThat(hosts.registered("four")).isFalse();
			Files.writeString(other.resolve("site.yaml"), "id: four\nhostname: four.test\n");
			assertThat(control.execute(register)).isEqualTo(IPCResponse.ok("four\tenabled"));
			assertThat(handlers.getHandlers()).hasSize(2);
			var request = "GET /assets/style.css HTTP/1.1\r\nHost: demo.test\r\nConnection: close\r\n\r\n";
			assertThat(connector.getResponse(request)).startsWith("HTTP/1.1 200").contains("body{}");
			assertThat(control.execute(new Command("disable_host").setHeader("host", "demo")))
					.isEqualTo(IPCResponse.ok("demo\tdisabled"));
			// A disabled host is stopped, so no handler serves its hostname any more.
			assertThat(connector.getResponse(request)).startsWith("HTTP/1.1 404");
			assertThat(handlers.getHandlers()).hasSize(1);
		} finally {
			server.stop();
			hosts.hosts().forEach(host -> {
				host.shutdown();
				ServiceRegistry.getInstance().removeSite(host.id());
			});
			injector.getInstance(Scheduler.class).shutdown();
			injector.getInstance(Engine.class).close(true);
		}
	}

	private record Connection(int port, Optional<String> password) implements IPCProperties {}

	@Test
	void authenticatedSocketConfirmsChangesAndUsesTheModulesEventBus() throws Exception {
		var injector = DefaultInjector.create(new ServerGlobalModule());
		var server = new JettyServer(injector);
		var sites = injector.getInstance(SiteActivationService.class);
		var events = injector.getInstance(Constants.DiScopes.SERVER, EventBus.class);
		var disabled = new CompletableFuture<String>();
		var checkout = new CompletableFuture<String>();
		events.register(HostDisabledEvent.class, event -> disabled.complete(event.host()));
		events.register(RepoCheckoutEvent.class, event -> checkout.complete(event.repo()));

		var properties = new Connection(0, Optional.of("secret"));
		var protocol = new IPCProtocol(server::fireServerEvent, properties, new HostControl(sites, List.of("demo")));
		try (var ipc = new IPCServer(properties, protocol)) {
			ipc.start();
			var command = new Command("disable_host").setHeader("host", "demo");
			var unauthorized = new IPCClient(new Connection(ipc.port(), Optional.empty()));
			assertThat(unauthorized.request(command).success()).isFalse();
			assertThat(sites.isEnabled("demo")).isTrue();
			var client = new IPCClient(new Connection(ipc.port(), properties.password()));
			assertThat(client.request(command)).isEqualTo(IPCResponse.ok("demo\tdisabled"));
			assertThat(disabled.get(3, TimeUnit.SECONDS)).isEqualTo("demo");
			assertThat(sites.isEnabled("demo")).isFalse();
			client.send(new Command("repo_checkout").setHeader("repo", "content"));
			assertThat(checkout.get(3, TimeUnit.SECONDS)).isEqualTo("content");
		}
	}
}
