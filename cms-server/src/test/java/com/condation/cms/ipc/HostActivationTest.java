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
