package com.condation.cms.hooksystem.registry;

/*-
 * #%L
 * CMS Api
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

import com.condation.cms.api.hooks.ContentTypeHooks;
import com.condation.cms.api.hooks.FilterFunction;
import com.condation.cms.hooksystem.FilterHook;
import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Multimap;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.extern.slf4j.Slf4j;

/**
 * Stores and provides sorted access to registered filter hooks.
 *
 * @author t.marx
 */
@Slf4j
public class FilterRegistry {

    private static final AtomicBoolean LEGACY_CONTENT_TYPE_WARNING_LOGGED = new AtomicBoolean();
    private final Multimap<String, FilterHook> hooks = ArrayListMultimap.create();

    public <T> void register(String name, FilterFunction<T> function, int priority) {
        String registeredName = canonicalName(name);
        if (ContentTypeHooks.REGISTER_LEGACY.equals(name)
                && LEGACY_CONTENT_TYPE_WARNING_LOGGED.compareAndSet(false, true)) {
            log.warn("Hook '{}' is deprecated; register content types with '{}' instead",
                    ContentTypeHooks.REGISTER_LEGACY, ContentTypeHooks.REGISTER);
        }
        hooks.put(registeredName, new FilterHook<>(registeredName, priority, function));
    }

    public List<FilterHook> get(String name) {
        return hooks.get(canonicalName(name)).stream()
                .sorted(Comparator.comparingInt(FilterHook::priority))
                .toList();
    }

    private static String canonicalName(String name) {
        return ContentTypeHooks.REGISTER_LEGACY.equals(name)
                ? ContentTypeHooks.REGISTER
                : name;
    }

    public void putAll(FilterRegistry source) {
        hooks.putAll(source.hooks);
    }
}
