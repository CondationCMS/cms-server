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

import com.condation.cms.api.utils.ServerUtil;
import com.condation.cms.core.configuration.ConfigSource;
import com.condation.cms.core.configuration.EnvironmentVariables;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class LayeredConfigSource implements ConfigSource {

	private final List<FileConfigSource> sources;
	private final EnvironmentVariables environment = new EnvironmentVariables(ServerUtil.getHome());
	private volatile Snapshot snapshot;

	public LayeredConfigSource(List<FileConfigSource> sources) {
		this.sources = List.copyOf(sources);
		this.snapshot = mergeSources();
	}

	@Override
	public synchronized boolean reload() {
		boolean changed = false;
		for (var source : sources) {
			try {
				changed |= source.reload();
			} catch (RuntimeException failure) {
				log.warn("Could not reload configuration file {} ({}). Keeping its previous values.",
						source.path(), failure.getClass().getSimpleName());
			}
		}
		if (changed) {
			snapshot = mergeSources();
		}
		return changed;
	}

	private Snapshot mergeSources() {
		Map<?, ?> merged = Map.of();
		boolean exists = false;
		for (var source : sources) {
			if (source.exists()) {
				merged = mergeMaps(merged, source.values());
				exists = true;
			}
		}
		return new Snapshot(merged, exists);
	}

	private static Map<?, ?> mergeMaps(Map<?, ?> base, Map<?, ?> overlay) {
		var merged = new LinkedHashMap<Object, Object>(base);
		overlay.forEach((key, value) -> {
			if (value != null) {
				merged.put(key, mergeValue(merged.get(key), value));
			}
		});
		return Collections.unmodifiableMap(merged);
	}

	private static Object mergeValue(Object base, Object overlay) {
		if (overlay instanceof Map<?, ?> map) {
			return mergeMaps(base instanceof Map<?, ?> previous ? previous : Map.of(), map);
		}
		if (overlay instanceof List<?> list) {
			var merged = new ArrayList<>();
			if (base instanceof List<?> previous) {
				merged.addAll(previous);
			}
			list.stream().map(element -> mergeValue(null, element)).forEach(merged::add);
			return Collections.unmodifiableList(merged);
		}
		return overlay;
	}

	@Override
	public boolean exists() {
		return snapshot.exists();
	}

	@Override
	public Object get(String field) {
		Object value = snapshot.values();
		for (var key : field.split("\\.")) {
			if (!(value instanceof Map<?, ?> map)) {
				return null;
			}
			value = map.get(key);
		}
		return ConfigMap.resolveValue(value, environment);
	}

	@Override
	public String getString(String field) {
		return get(field) instanceof String value ? value : null;
	}

	@Override
	@SuppressWarnings("unchecked")
	public Map<String, Object> getMap(String field) {
		return get(field) instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<Object> getList(String field) {
		return get(field) instanceof List<?> list ? (List<Object>) list : List.of();
	}

	private record Snapshot(Map<?, ?> values, boolean exists) {
	}
}
