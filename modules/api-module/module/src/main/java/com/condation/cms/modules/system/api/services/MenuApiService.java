package com.condation.cms.modules.system.api.services;

/*-
 * #%L
 * CMS Api Module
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

import com.condation.cms.api.menu.MenuItem;
import com.condation.cms.api.menu.MenuService;
import com.condation.cms.core.menu.MenuPresentation;
import com.condation.elements.hooks.api.HookSystem;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Public view of explicitly published, stored site menus. */
public class MenuApiService {

	private final MenuService menus;
	private final HookSystem hooks;

	public MenuApiService(MenuService menus, HookSystem hooks) {
		this.menus = menus;
		this.hooks = hooks;
	}

	public MenuList list() throws IOException {
		return new MenuList(menus.list().stream()
				.filter(menu -> menu.apiEnabled())
				.map(menu -> new MenuSummary(menu.id(), menu.name()))
				.toList());
	}

	public Optional<MenuDetail> get(String id, String current) throws IOException {
		Set<String> selectedUrls = Set.of();
		if (current != null) {
			String normalized = MenuPresentation.normalizeInternalUrl(current);
			if (normalized == null || !current.trim().startsWith("/")) {
				throw new IllegalArgumentException("Invalid current parameter");
			}
			selectedUrls = Set.of(normalized);
		}
		final Set<String> currentUrls = selectedUrls;
		return menus.get(id)
				.filter(menu -> menu.apiEnabled())
				.map(menu -> MenuPresentation.prepare(menu, hooks, currentUrls))
				.map(menu -> new MenuDetail(menu.id(), menu.name(), menu.items()));
	}

	public record MenuList(List<MenuSummary> menus) {}
	public record MenuSummary(String id, String name) {}
	public record MenuDetail(String id, String name, List<MenuItem> items) {}
}
