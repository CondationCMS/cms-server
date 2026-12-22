package com.condation.cms.core.menu;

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

import com.condation.cms.api.hooks.Hooks;
import com.condation.cms.api.menu.Menu;
import com.condation.cms.api.menu.MenuItem;
import com.condation.elements.hooks.api.HookSystem;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Builds request-local menu items for templates and the public API. */
public final class MenuPresentation {

	private MenuPresentation() {
	}

	public static Menu prepare(Menu menu, HookSystem hooks, Set<String> currentUrls) {
		List<MenuItem> items = copyItems(menu.items(), currentUrls);
		if (hooks != null) {
			items = hooks.doFilter(Hooks.MENU_FILTER.hook(menu.id()), items);
		}
		return new Menu(menu.id(), menu.name(), enabledItems(copyItems(items, currentUrls)), menu.apiEnabled());
	}

	private static List<MenuItem> enabledItems(List<MenuItem> items) {
		List<MenuItem> visible = new ArrayList<>();
		for (MenuItem item : items) {
			if (item.enabled()) {
				visible.add(new MenuItem(item.id(), item.type(), item.label(), item.url(),
						item.target(), true, enabledItems(item.children()), item.current()));
			}
		}
		return visible;
	}

	private static List<MenuItem> copyItems(List<MenuItem> items, Set<String> currentUrls) {
		List<MenuItem> copies = new ArrayList<>();
		for (MenuItem item : items) {
			String itemUrl = normalizeInternalUrl(item.url());
			boolean current = "link".equals(item.type()) && itemUrl != null && currentUrls.contains(itemUrl);
			copies.add(new MenuItem(item.id(), item.type(), item.label(), item.url(),
					item.target(), item.enabled(), copyItems(item.children(), currentUrls), current));
		}
		return copies;
	}

	public static String normalizeInternalUrl(String url) {
		if (url == null) {
			return null;
		}
		String normalized = url.trim();
		if (normalized.isEmpty() || normalized.startsWith("//") || normalized.contains(":")) {
			return null;
		}
		int queryIndex = normalized.indexOf('?');
		int fragmentIndex = normalized.indexOf('#');
		int suffixIndex;
		if (queryIndex < 0) {
			suffixIndex = fragmentIndex;
		} else if (fragmentIndex < 0) {
			suffixIndex = queryIndex;
		} else {
			suffixIndex = Math.min(queryIndex, fragmentIndex);
		}
		if (suffixIndex >= 0) {
			normalized = normalized.substring(0, suffixIndex);
		}
		if (normalized.isEmpty()) {
			return null;
		}
		if (!normalized.startsWith("/")) {
			normalized = "/" + normalized;
		}
		while (normalized.length() > 1 && normalized.endsWith("/")) {
			normalized = normalized.substring(0, normalized.length() - 1);
		}
		return normalized;
	}
}
