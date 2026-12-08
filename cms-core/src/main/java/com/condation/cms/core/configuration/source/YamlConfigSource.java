package com.condation.cms.core.configuration.source;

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

import com.condation.cms.core.configuration.ConfigSource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.yaml.snakeyaml.Yaml;

public class YamlConfigSource extends FileConfigSource {

	public static ConfigSource build(Path file) throws IOException {
		return new YamlConfigSource(file);
	}

	YamlConfigSource(Path file) throws IOException {
		super(file, YamlConfigSource::read);
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> read(Path file) throws IOException {
		try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			Map<String, Object> values = new Yaml().load(reader);
			return values == null ? Map.of() : values;
		}
	}
}
