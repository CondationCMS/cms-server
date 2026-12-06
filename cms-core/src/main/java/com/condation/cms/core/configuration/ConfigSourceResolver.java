package com.condation.cms.core.configuration;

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

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class ConfigSourceResolver {

	private ConfigSourceResolver() {
	}

	public static List<Path> resolve(Path siteBase, SiteConfigurationContext context, Path relativeName) {
		relativeName = relativeName.normalize();
		if (relativeName.getRoot() != null || relativeName.toString().isBlank() || relativeName.startsWith("..")) {
			throw new IllegalArgumentException("Expected a site-relative configuration name: " + relativeName);
		}

		var sources = new ArrayList<>(formats(siteBase.resolve(relativeName)));
		var environmentName = relativeName.resolveSibling(relativeName.getFileName() + "-" + context.environment());
		sources.addAll(formats(siteBase.resolve(environmentName)).reversed());
		for (var profile : context.profiles()) {
			sources.addAll(formats(siteBase.resolve("profiles").resolve(profile).resolve(relativeName)));
		}
		return List.copyOf(sources);
	}

	static List<Path> formats(Path name) {
		return List.of(
				name.resolveSibling(name.getFileName() + ".toml"),
				name.resolveSibling(name.getFileName() + ".yaml"));
	}
}
