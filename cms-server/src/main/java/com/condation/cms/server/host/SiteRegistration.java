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
import com.condation.cms.api.SiteProperties;
import com.condation.cms.api.utils.ServerUtil;
import com.condation.cms.core.configuration.ConfigurationFactory;
import com.condation.cms.core.configuration.SiteConfigurationContext;
import com.condation.cms.core.configuration.properties.ExtendedSiteProperties;
import com.condation.cms.core.configuration.properties.ExtendedThemeProperties;
import com.condation.cms.core.utils.SiteUtil;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class SiteRegistration {

	private SiteRegistration() {}

	static SiteUtil.Site validate(String id, List<Path> folders, List<VHost> existing,
			SiteConfigurationContext context) throws IOException {
		checkProviderFolders(id, folders);
		var site = findSite(id);
		var props = new ExtendedSiteProperties(ConfigurationFactory.siteConfiguration(site.basePath(), context));
		if (!props.contextPath().startsWith("/") || props.hostnames().stream().anyMatch(String::isBlank)) {
			throw new IOException("Invalid hostname or context path for " + id);
		}
		checkThemes(props);
		checkConflicts(site, props, existing);
		return site;
	}

	private static void checkProviderFolders(String id, List<Path> folders) throws IOException {
		var root = ServerUtil.getPath(Constants.Folders.HOSTS).toAbsolutePath().normalize();
		for (var folder : folders) {
			var path = folder.toAbsolutePath().normalize();
			if (root.equals(path.getParent()) && (!SiteUtil.isSite(path) || !id.equals(SiteUtil.readSite(path).id()))) {
				throw new IOException("Expected site " + id + " in " + path.getFileName());
			}
		}
	}

	private static SiteUtil.Site findSite(String id) throws IOException {
		var matches = new ArrayList<SiteUtil.Site>();
		var unreadable = new ArrayList<String>();
		// Read each folder separately so a broken unrelated site does not block this one.
		for (var path : SiteUtil.sitePaths()) {
			try {
				var site = SiteUtil.readSite(path);
				if (id.equals(site.id())) {
					matches.add(site);
				}
			} catch (IOException | RuntimeException _) {
				unreadable.add(String.valueOf(path.getFileName()));
			}
		}
		if (matches.isEmpty()) {
			throw new IOException(unreadable.isEmpty() ? "Unknown site: " + id
					: "Unknown site: " + id + " (unreadable site folders: " + String.join(", ", unreadable) + ")");
		}
		if (matches.size() != 1) {
			throw new IOException("Duplicate site ID: " + id);
		}
		var site = matches.getFirst();
		var config = ConfigurationFactory.baseSiteConfiguration(site.basePath());
		if (!id.equals(config.getString("id"))) {
			throw new IOException("Missing or incorrect base site ID: " + id);
		}
		return site;
	}

	private static void checkConflicts(SiteUtil.Site site, SiteProperties props, List<VHost> existing) throws IOException {
		var sitePaths = paths(props);
		for (var host : existing) {
			if (sameFolder(host.basePath(), site.basePath())) {
				throw new IOException("Site directory already in use by " + host.id());
			}
			var other = host.getInjector().getInstance(SiteProperties.class);
			if (sitePaths.stream().anyMatch(paths(other)::contains)
					&& props.hostnames().stream().anyMatch(name -> other.hostnames().stream().anyMatch(name::equalsIgnoreCase))) {
				throw new IOException("Hostname and context path already in use by " + host.id());
			}
		}
	}

	// A running host whose folder was moved or deleted cannot share the new site's folder.
	private static boolean sameFolder(Path existing, Path candidate) throws IOException {
		try {
			return Files.isSameFile(existing, candidate);
		} catch (NoSuchFileException e) {
			return false;
		}
	}

	private static Set<String> paths(SiteProperties site) {
		var path = site.contextPath();
		if (site.theme() == null) {
			return Set.of(path);
		}
		var themePath = "/".equals(path) ? "/theme" : path + "/theme";
		return Set.of(path, themePath);
	}

	private static void checkThemes(SiteProperties props) throws IOException {
		var visited = new HashSet<String>();
		String name = props.theme();
		while (name != null) {
			if (!visited.add(name)) {
				throw new IOException("Circular theme reference: " + name);
			}
			var dir = ServerUtil.getPath(Constants.Folders.THEMES).resolve(name);
			if (!Files.isRegularFile(dir.resolve("theme.toml")) && !Files.isRegularFile(dir.resolve("theme.yaml"))) {
				throw new IOException("Missing theme: " + name);
			}
			var theme = new ExtendedThemeProperties(ConfigurationFactory.themeConfiguration("theme", name));
			name = theme.parent();
		}
	}
}
