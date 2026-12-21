package com.condation.cms.cli.commands.server;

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



import com.condation.cms.api.ServerContext;
import com.condation.cms.api.ServerProperties;
import com.condation.cms.cli.tools.CLIServerUtils;
import com.condation.cms.cli.tools.ModulesUtil;
import com.condation.cms.cli.tools.ThemesUtil;
import com.condation.cms.api.site.SiteActivationService;
import com.condation.cms.ipc.HostControl;
import com.condation.cms.ipc.IPCProtocol;
import com.condation.cms.ipc.IPCServer;
import com.condation.cms.server.configs.ServerGlobalModule;
import com.condation.cms.server.JettyServer;
import com.condation.cms.core.injector.DefaultInjector;
import java.io.IOException;
import java.util.Properties;
import lombok.extern.slf4j.Slf4j;
import picocli.CommandLine;

/**
 *
 * @author t.marx
 */
@CommandLine.Command(
		name = "start", 
		description = "starts the server")
@Slf4j
public class Startup implements Runnable {

	@Override
	public void run() {
		try (var startupLock = CLIServerUtils.lockStartup()) {
			
			var cmsProcess = CLIServerUtils.getCMSProcess();
			if (cmsProcess.isPresent()) {
				System.err.println("cms server is running, please stop it firste");
				System.exit(10);
			}
			
			System.setProperty("polyglot.engine.WarnInterpreterOnly", "false");
			System.setProperty("polyglotimpl.DisableClassPathIsolation", "true");
            System.setProperty("polyglotimpl.AttachLibraryFailureAction","ignore");
			//System.setProperty("polyglot.engine.WarnVirtualThreadSupport", "false");

			var globalInjector = DefaultInjector.create(new ServerGlobalModule());
			ServerProperties properties = globalInjector.getInstance(ServerProperties.class);
			
			checkInstalledModules();
			checkInstalledThemes();
			
			printStartup(properties);

			ServerContext.IS_DEV = properties.dev();
			
			var server = new JettyServer(globalInjector);
			
			server.startup();
			var hosts = new HostControl(globalInjector.getInstance(SiteActivationService.class), server.hostManager());
			var protocol = new IPCProtocol(server::fireServerEvent, properties.ipc(), hosts);
			new IPCServer(properties.ipc(), protocol).start();
			CLIServerUtils.writePidFile();
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}

	private void checkInstalledThemes () {
		var requiredThemes = ThemesUtil.getRequiredThemes();
		log.trace("check required themes: " + requiredThemes);
		if (!ThemesUtil.allInstalled(requiredThemes)) {
			var toInstall = ThemesUtil.filterUnInstalled(requiredThemes);
			log.error("following themes are missing");
			toInstall.forEach(log::error);
			log.error("install via: server.<sh|bat> theme get <module_id>");
			System.exit(1);
		} else {
			log.trace("all required themes are intalled");
		}
	}
	
	private void checkInstalledModules() {
		var modules = ModulesUtil.getRequiredModules();
		log.trace("check required modules: " + modules);
		if (!ModulesUtil.allInstalled(modules)) {
			var toInstall = ModulesUtil.filterUnInstalled(modules);
			log.error("following modules are missing");
			toInstall.forEach(log::error);
			log.error("install via: server.<sh|bat> module get <module_id>");
			System.exit(1);
		} else {
			log.trace("all required modules are intalled");
		}
	}


	private static void printStartup(ServerProperties properties) throws IOException {
		try (var in = com.condation.cms.Startup.class.getResourceAsStream("application.properties")) {
			Properties props = new Properties();
			props.load(in);

			log.info("starting {} version {}", props.getProperty("name"), props.getProperty("version"));
			log.info("build {}", props.getProperty("build.date"));
			log.info("environment {}", properties.env());
		}
	}
}
