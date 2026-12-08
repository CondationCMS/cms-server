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

import com.condation.cms.api.utils.ServerUtil;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;

class ModulesUtilTest {

	@Test
	void findsModulesFromEffectiveSitesAndTheirSelectedThemes(@TempDir Path home) throws IOException {
		write(home, "server.toml", """
				env = "dev"
				profiles = ["authoring"]

				[modules]
				active = ["server-module", "shared-module"]
				""");
		var environment = System.getenv().getOrDefault("CMS_ENV", System.getProperty("cms.env", "dev"));
		write(home, "hosts/demo/site.toml", """
				id = "demo"
				theme = "base-theme"

				[modules]
				active = ["site-module", "shared-module"]
				""");
		write(home, "hosts/demo/site-%s.toml".formatted(environment), """
				[modules]
				active = ["environment-module"]
				""");
		write(home, "hosts/demo/profiles/authoring/site.yaml", """
				theme: authoring-theme
				modules:
				  active: [ui-module]
				""");
		write(home, "hosts/demo/profiles/delivery/site.yaml", "modules: {active: [delivery-module]}");
		write(home, "hosts/other/site.yaml", "modules: {active: [other-site-module]}");
		write(home, "themes/authoring-theme/theme.toml", """
				parent = "parent-theme"

				[modules]
				active = ["theme-module"]
				""");
		write(home, "themes/parent-theme/theme.yaml", "modules: {active: [parent-theme-module]}");
		write(home, "themes/base-theme/theme.yaml", "modules: {active: [unused-theme-module]}");

		try (var serverUtil = mockStatic(ServerUtil.class, CALLS_REAL_METHODS)) {
			serverUtil.when(ServerUtil::getHome).thenReturn(home);
			assertThat(ModulesUtil.getRequiredModules()).containsExactlyInAnyOrder(
					"server-module", "shared-module", "site-module", "environment-module", "ui-module",
					"other-site-module", "theme-module", "parent-theme-module");
		}
	}

	private static void write(Path home, String relativeName, String contents) throws IOException {
		var path = home.resolve(relativeName);
		Files.createDirectories(path.getParent());
		Files.writeString(path, contents);
	}
}
