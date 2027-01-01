package com.condation.cms.modules.ui.auth;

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

import java.util.LinkedHashMap;
import java.util.function.Predicate;

// Owned exclusively by UISessionService. Its monitor covers compound operations.
final class InMemorySessionStore<T> implements SessionStore<T> {
	private final LinkedHashMap<String, T> entries = new LinkedHashMap<>();
	private final int limit;

	InMemorySessionStore(int limit) {
		this.limit = limit;
	}

	public T get(String key) {
		return entries.get(key);
	}

	public void put(String key, T value) {
		entries.put(key, value);
		if (entries.size() > limit) {
			entries.pollFirstEntry();
		}
	}

	public void remove(String key) {
		entries.remove(key);
	}

	public void removeIf(Predicate<T> predicate) {
		entries.values().removeIf(predicate);
	}

	public void clear() {
		entries.clear();
	}
}
