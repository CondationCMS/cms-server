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

import com.condation.cms.api.menu.Menu;
import com.condation.cms.api.menu.MenuItem;
import com.condation.cms.api.menu.MenuService;
import com.condation.cms.api.hooks.Hooks;
import com.condation.cms.core.configuration.GSONProvider;
import com.condation.elements.hooks.CMSHookSystem;
import com.condation.elements.hooks.api.FilterContext;
import java.util.List;
import java.util.Optional;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class MenuApiServiceTest {

	@Test
	void publishesOnlyOptedInMenusAndEnabledItems() throws Exception {
		MenuItem visible = new MenuItem("group", "heading", "Group", "", "_self", true, List.of(
				new MenuItem("current", "link", "Current", "/about/?source=menu", "_self", true, List.of()),
				new MenuItem("hidden-child", "link", "Hidden", "/hidden", "_self", false, List.of())));
		Menu publicMenu = new Menu("main", "Main", List.of(visible,
				new MenuItem("hidden", "link", "Hidden", "/hidden", "_self", false, List.of())), true);
		Menu privateMenu = new Menu("internal", "Internal", List.of(), false);
		MenuService menus = Mockito.mock(MenuService.class);
		Mockito.when(menus.list()).thenReturn(List.of(privateMenu, publicMenu));
		Mockito.when(menus.get("main")).thenReturn(Optional.of(publicMenu));
		Mockito.when(menus.get("internal")).thenReturn(Optional.of(privateMenu));
		MenuApiService service = new MenuApiService(menus, null);

		Assertions.assertThat(service.list().menus()).extracting(MenuApiService.MenuSummary::id)
				.containsExactly("main");
		Assertions.assertThat(service.get("internal", null)).isEmpty();
		var defaultMenu = service.get("main", null).orElseThrow();
		Assertions.assertThat(defaultMenu.items()).extracting(MenuItem::id).containsExactly("group");
		Assertions.assertThat(defaultMenu.items().getFirst().children()).extracting(MenuItem::id)
				.containsExactly("current");
		Assertions.assertThat(defaultMenu.items().getFirst().children().getFirst().current()).isFalse();
		Assertions.assertThat(service.get("main", "/about").orElseThrow()
				.items().getFirst().children().getFirst().current()).isTrue();
		Assertions.assertThat(GSONProvider.GSON.toJson(defaultMenu)).doesNotContain("apiEnabled");
		Assertions.assertThatThrownBy(() -> service.get("main", "https://example.com"))
					.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void appliesTheTemplateMenuFilterBeforeRemovingDisabledItems() throws Exception {
		MenuService menus = Mockito.mock(MenuService.class);
		Mockito.when(menus.get("main")).thenReturn(Optional.of(
				new Menu("main", "Main", List.of(), true)));
		CMSHookSystem hooks = new CMSHookSystem();
		hooks.registerFilter(Hooks.MENU_FILTER.hook("main"),
				(FilterContext<List<MenuItem>> context) -> {
					context.value().add(new MenuItem("added", "link", "Added", "/added", "_self", true, List.of()));
					context.value().add(new MenuItem("hidden", "link", "Hidden", "/hidden", "_self", false, List.of()));
					return context.value();
				});

		var result = new MenuApiService(menus, hooks).get("main", "/added").orElseThrow();
		Assertions.assertThat(result.items()).extracting(MenuItem::id).containsExactly("added");
		Assertions.assertThat(result.items().getFirst().current()).isTrue();
	}
}
