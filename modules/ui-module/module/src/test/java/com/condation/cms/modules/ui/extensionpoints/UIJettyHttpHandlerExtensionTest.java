package com.condation.cms.modules.ui.extensionpoints;

/*-
 * #%L
 * UI Module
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

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

class UIJettyHttpHandlerExtensionTest {

	@TempDir
	Path tempDir;

	@Test
	void resolvesManagerResourcesFromExplodedDirectory() throws Exception {
		Path manager = tempDir.resolve("resources with spaces").resolve("manager");
		Path action = manager.resolve("actions").resolve("example.js");
		Files.createDirectories(action.getParent());
		Files.writeString(action, "export const example = true;");

		Path root = UIJettyHttpHandlerExtension.resourcePath(manager.toUri());

		assertThat(Files.readString(root.resolve("actions").resolve("example.js")))
				.isEqualTo("export const example = true;");
	}

	@Test
	void resolvesManagerResourcesFromJar() throws Exception {
		Path jar = tempDir.resolve("manager resources.jar");
		try (var output = new ZipOutputStream(Files.newOutputStream(jar))) {
			output.putNextEntry(new ZipEntry("manager/actions/example.js"));
			output.write("export const example = true;".getBytes(StandardCharsets.UTF_8));
			output.closeEntry();
		}
		URI managerUri = URI.create("jar:" + jar.toUri() + "!/manager");

		Path root = UIJettyHttpHandlerExtension.resourcePath(managerUri);

		try {
			assertThat(Files.readString(root.resolve("actions").resolve("example.js")))
					.isEqualTo("export const example = true;");
		} finally {
			root.getFileSystem().close();
		}
	}
}
