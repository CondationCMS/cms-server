package com.condation.cms.cli.tools;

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
import com.condation.cms.api.utils.ServerUtil;
import com.condation.cms.core.utils.SiteUtil;
import com.condation.cms.cli.commands.modules.AbstractModuleCommand;
import com.condation.cms.core.configuration.ConfigurationFactory;
import com.condation.cms.core.configuration.SiteConfigurationContext;
import com.condation.cms.core.configuration.properties.ExtendedServerProperties;
import com.condation.cms.core.configuration.properties.ExtendedSiteProperties;
import com.condation.cms.core.configuration.properties.ExtendedThemeProperties;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;

/**
 *
 * @author t.marx
 */
@Slf4j
public class ModulesUtil {

	public static boolean allInstalled(Set<String> modules) {
		return modules.stream().allMatch(AbstractModuleCommand::isInstalled);
	}

	public static Set<String> filterUnInstalled(Set<String> modules) {
		return modules.stream().filter(module -> !AbstractModuleCommand.isInstalled(module)).collect(Collectors.toSet());
	}

	public static Set<String> getRequiredModules() {
		Set<String> requiredModules = new HashSet<>();
		try {
			var serverConfig = ConfigurationFactory.serverConfiguration();
			var serverProperties = new ExtendedServerProperties(serverConfig);
			var siteContext = SiteConfigurationContext.from(serverConfig);
			requiredModules.addAll(serverProperties.activeModules());

			var hosts = ServerUtil.getPath(Constants.Folders.HOSTS);
			var themes = serverProperties.getThemesFolder();
			if (Files.exists(hosts)) {
				try (var hostStream = Files.list(hosts)) {
					for (var site : hostStream.filter(ModulesUtil::isHost).toList()) {
						addSiteModules(requiredModules, site, siteContext, themes);
					}
				}
			}
		} catch (IOException ex) {
			log.error("", ex);
		}

		return requiredModules;
	}

	private static void addSiteModules(Set<String> modules, Path site, SiteConfigurationContext siteContext, Path themes) {
		try {
			var siteProperties = new ExtendedSiteProperties(ConfigurationFactory.siteConfiguration(site, siteContext));
			modules.addAll(siteProperties.activeModules());
			addThemeModules(modules, themes, siteProperties.theme());
		} catch (IOException ex) {
			log.error("Could not read required modules for site {}", site, ex);
		}
	}

	private static void addThemeModules(Set<String> modules, Path themes, String theme) throws IOException {
		if (theme == null) {
			return;
		}
		var themeProperties = themeProperties(themes.resolve(theme));
		modules.addAll(themeProperties.activeModules());
		if (themeProperties.parent() != null) {
			modules.addAll(themeProperties(themes.resolve(themeProperties.parent())).activeModules());
		}
	}

	private static ExtendedThemeProperties themeProperties(Path themePath) throws IOException {
		return new ExtendedThemeProperties(ConfigurationFactory.themeConfiguration("theme", themePath.getFileName().toString()));
	}

	public static boolean isHost(Path host) {
		return SiteUtil.isSite(host);
	}
}
