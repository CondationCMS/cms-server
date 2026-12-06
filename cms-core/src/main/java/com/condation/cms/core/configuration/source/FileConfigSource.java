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

import com.condation.cms.api.utils.MapUtil;
import com.condation.cms.api.utils.ServerUtil;
import com.condation.cms.core.configuration.ConfigSource;
import com.condation.cms.core.configuration.EnvironmentVariables;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public abstract class FileConfigSource implements ConfigSource {

	private final Path file;
	private final Reader reader;
	private final EnvironmentVariables environment;
	private volatile Snapshot snapshot;

	public static FileConfigSource open(Path path) throws IOException {
		var name = path.getFileName().toString();
		if (name.endsWith(".toml")) {
			return new TomlConfigSource(path);
		}
		if (name.endsWith(".yaml")) {
			return new YamlConfigSource(path);
		}
		throw new IllegalArgumentException("Unsupported configuration file: " + path);
	}

	FileConfigSource(Path file, Reader reader) throws IOException {
		this.file = file;
		this.reader = reader;
		this.environment = new EnvironmentVariables(ServerUtil.getHome());
		this.snapshot = load(modifiedTime());
	}

	private FileTime modifiedTime() throws IOException {
		try {
			return Files.getLastModifiedTime(file);
		} catch (NoSuchFileException e) {
			return null;
		}
	}

	private Snapshot load(FileTime modified) throws IOException {
		if (modified == null) {
			return new Snapshot(null, Map.of());
		}
		return new Snapshot(modified, reader.read(file));
	}

	public Path path() {
		return file;
	}

	Map<String, Object> values() {
		return snapshot.values();
	}

	@Override
	public synchronized boolean reload() {
		try {
			var modified = modifiedTime();
			if (Objects.equals(modified, snapshot.modified())) {
				return false;
			}
			snapshot = load(modified);
			return true;
		} catch (IOException e) {
			throw new UncheckedIOException("Could not reload configuration file " + file, e);
		}
	}

	@Override
	public boolean exists() {
		return snapshot.modified() != null;
	}

	@Override
	public String getString(String field) {
		return environment.resolveEnvVars((String) MapUtil.getValue(snapshot.values(), field));
	}

	@Override
	public Object get(String field) {
		return ConfigMap.resolveValue(MapUtil.getValue(snapshot.values(), field), environment);
	}

	@Override
	public Map<String, Object> getMap(String field) {
		return new ConfigMap(MapUtil.getValue(snapshot.values(), field, Map.of()));
	}

	@Override
	public List<Object> getList(String field) {
		return new ConfigList(MapUtil.getValue(snapshot.values(), field, List.of()));
	}

	@FunctionalInterface
	interface Reader {
		Map<String, Object> read(Path file) throws IOException;
	}

	private record Snapshot(FileTime modified, Map<String, Object> values) {
	}
}
