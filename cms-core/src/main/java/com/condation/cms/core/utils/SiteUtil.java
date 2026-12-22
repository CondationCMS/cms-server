package com.condation.cms.core.utils;

/*-
 * #%L
 * CMS Core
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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.condation.cms.api.SiteProperties;
import com.condation.cms.api.theme.Theme;
import com.condation.cms.api.utils.ServerUtil;
import com.condation.cms.core.configuration.ConfigurationFactory;
import com.condation.cms.core.configuration.properties.ExtendedSiteProperties;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;

/**
 *
 * @author thmar
 */
@Slf4j
public class SiteUtil {

	private SiteUtil() {
	}

	public static boolean isSite(Path check) {
		return Files.exists(check.resolve("site.yaml"))
				|| Files.exists(check.resolve("site.toml"));
	}

	public static Site readSite(Path path) throws IOException {
		var siteConfig = ConfigurationFactory.baseSiteConfiguration(path);
		return new Site(new ExtendedSiteProperties(siteConfig).id(), path);
	}

	public static List<Path> sitePaths() throws IOException {
		var root = ServerUtil.getPath(Constants.Folders.HOSTS);
		if (Files.notExists(root)) {
			return List.of();
		}
		try (var paths = Files.list(root)) {
			return paths.filter(SiteUtil::isSite).toList();
		}
	}

	public static Stream<Site> sitesStream() throws IOException {
		var sites = new ArrayList<Site>();
		for (var path : sitePaths()) {
			// One broken site folder must not hide all other sites.
			try {
				sites.add(readSite(path));
			} catch (IOException | RuntimeException e) {
				log.error("Skipping unreadable site folder {}", path, e);
			}
		}
		return sites.stream();
	}

	public static List<String> getActiveModules(SiteProperties siteProperties, Theme theme) {
		List<String> activeModules = new ArrayList<>();
		activeModules.addAll(siteProperties.activeModules());
		if (!theme.empty()) {
			activeModules.addAll(theme.properties().activeModules());

			if (theme.getParentTheme() != null) {
				activeModules.addAll(theme.getParentTheme().properties().activeModules());
			}
		}
		return activeModules;
	}

	public static String getRequiredTheme(SiteProperties siteProperties, Theme theme) {
		return siteProperties.theme();
	}

	public record Site(String id, Path basePath) {
		
	}
}
