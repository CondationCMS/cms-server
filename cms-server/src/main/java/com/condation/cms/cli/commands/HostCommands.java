package com.condation.cms.cli.commands;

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


import com.condation.cms.cli.commands.host.ReloadHost;
import com.condation.cms.cli.commands.host.ReIndexHost;
import com.condation.cms.api.site.SiteActivationService;
import com.condation.cms.cli.tools.CLIServerUtils;
import com.condation.cms.core.configuration.ConfigurationFactory;
import com.condation.cms.core.configuration.properties.ExtendedServerProperties;
import com.condation.cms.core.injector.DefaultInjector;
import com.condation.cms.core.utils.SiteUtil;
import com.condation.cms.ipc.Command;
import com.condation.cms.ipc.HostControl;
import com.condation.cms.ipc.IPCClient;
import com.condation.cms.ipc.IPCResponse;
import com.condation.cms.server.configs.ServerGlobalModule;
import java.io.IOException;
import java.time.Duration;
import picocli.CommandLine;

/**
 *
 * @author t.marx
 */
@CommandLine.Command(
		name = "host",
		description = {
			"Host/site related commands"
		},
		mixinStandardHelpOptions = true,
		subcommands = {
			ReloadHost.class,
			ReIndexHost.class
		})
public class HostCommands implements Runnable {

	@CommandLine.Spec
	private CommandLine.Model.CommandSpec commandSpec;

	// enable_host runs provider checkout and site startup before the server replies.
	@CommandLine.Option(names = "--timeout", defaultValue = "1800", scope = CommandLine.ScopeType.INHERIT,
			description = "Seconds to wait for the server reply (0 = no limit, default: ${DEFAULT-VALUE})")
	private long timeoutSeconds;

	@Override
	public void run() {
		commandSpec.commandLine().usage(commandSpec.commandLine().getOut());
	}

	@CommandLine.Command(name = "enable", description = "Register or enable a site by ID")
	int enable(@CommandLine.Parameters(paramLabel = "<site-id>") String id) {
		return execute(new Command("enable_host").setHeader("host", id));
	}

	@CommandLine.Command(name = "disable", description = "Disable a site and pause associated checkouts")
	int disable(@CommandLine.Parameters(paramLabel = "<site-id>") String id) {
		return execute(new Command("disable_host").setHeader("host", id));
	}

	@CommandLine.Command(name = "status", description = "Show the activation state of a site")
	int status(@CommandLine.Parameters(paramLabel = "<site-id>") String id) {
		return execute(new Command("status_host").setHeader("host", id));
	}

	@CommandLine.Command(name = "list", description = "List site IDs and activation states")
	int list() {
		return execute(new Command("list_hosts"));
	}

	private int execute(Command command) {
		var line = commandSpec.commandLine();
		try {
			var response = request(command);
			(response.success() ? line.getOut() : line.getErr()).println(response.message());
			return response.success() ? 0 : 1;
		} catch (IOException | RuntimeException e) {
			line.getErr().println("Host command failed: " + e.getMessage());
			return 1;
		}
	}

	private IPCResponse request(Command command) throws IOException {
		if (CLIServerUtils.getCMSProcess().isEmpty()) {
			try (var _ = CLIServerUtils.lockStartup()) {
				if (CLIServerUtils.getCMSProcess().isEmpty()) {
					var injector = DefaultInjector.create(new ServerGlobalModule());
					var ids = SiteUtil.sitesStream().map(SiteUtil.Site::id).toList();
					return new HostControl(injector.getInstance(SiteActivationService.class), ids).execute(command);
				}
			}
		}
		var properties = new ExtendedServerProperties(ConfigurationFactory.serverConfiguration());
		return new IPCClient(properties.ipc(), Duration.ofSeconds(timeoutSeconds)).request(command);
	}
}
