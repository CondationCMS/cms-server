package com.condation.cms.modules.ui.utils;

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
import com.condation.cms.api.hooks.ContentTypeHooks;
import com.condation.cms.api.ui.elements.CollectionType;
import com.condation.cms.api.ui.elements.ContentTypes;
import com.condation.cms.api.ui.elements.PageTemplate;
import com.condation.cms.api.ui.elements.Menu;
import com.condation.cms.api.ui.elements.MenuEntry;
import com.condation.elements.hooks.CMSHookSystem;
import com.condation.elements.hooks.api.FilterContext;
import com.condation.elements.hooks.api.HookSystem;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 *
 * @author thorstenmarx
 */
public class UIHooksTest {

	@Test
	void contentTypesRegisteredWithBothHookNamesAreAvailable() {
		HookSystem hookSystem = new CMSHookSystem();
		List<String> invocationOrder = new ArrayList<>();
		hookSystem.registerFilter(ContentTypeHooks.REGISTER_LEGACY, (FilterContext<ContentTypes> context) -> {
			invocationOrder.add("legacy");
			context.value().registerCollection(new CollectionType("legacy", Map.of()));
			return context.value();
		}, 20);
		hookSystem.registerFilter(ContentTypeHooks.REGISTER, (FilterContext<ContentTypes> context) -> {
			invocationOrder.add("modern");
			context.value().registerPageTemplate(new PageTemplate("modern", "modern.html"));
			return context.value();
		}, 10);

		ContentTypes contentTypes = new UIHooks(hookSystem).contentTypes();

		Assertions.assertThat(contentTypes.getPageTemplate("modern")).isPresent();
		Assertions.assertThat(contentTypes.getCollection("legacy")).isPresent();
		Assertions.assertThat(invocationOrder).containsExactly("modern", "legacy");

		ContentTypes legacyInvocation = hookSystem.doFilter(ContentTypeHooks.REGISTER_LEGACY, new ContentTypes());
		Assertions.assertThat(legacyInvocation.getPageTemplate("modern")).isPresent();
		Assertions.assertThat(legacyInvocation.getCollection("legacy")).isPresent();
	}

	@Test
	public void registerMenuEntry() {

		HookSystem hookSystem = new CMSHookSystem();

		hookSystem.registerFilter(UIHooks.HOOK_MENU, (FilterContext<Menu> context) -> {
			var menu = context.value();
			
			menu.addMenuEntry(MenuEntry.builder()
					.children(new ArrayList<>(List.of(MenuEntry.builder().id("child1").name("Child1").build())))
					.name("Parent1")
					.id("p1")
					.build());
			
			return menu;
		});

		UIHooks uiHooks = new UIHooks(hookSystem);

		var entries = uiHooks.menu().entries();
		Assertions.assertThat(entries).hasSize(1);
		Assertions.assertThat(entries.getFirst().getChildren()).hasSize(1);
	}

	@Test
	public void registerMenuEntryAreSorted() {

		HookSystem hookSystem = new CMSHookSystem();

		hookSystem.registerFilter(UIHooks.HOOK_MENU, (FilterContext<Menu> context) -> {
			var menu = context.value();
			
			menu.addMenuEntry(MenuEntry.builder()
					.id("parent55")
					.name("parent55")
					.position(55)
					.build());
			menu.addMenuEntry(MenuEntry.builder()
					.name("parent66")
					.id("parent66")
					.position(66)
					.build());
			menu.addMenuEntry(MenuEntry.builder()
					.name("parent44")
					.id("parent44")
					.position(44)
					.build());
			
			return menu;
		});

		UIHooks uiHooks = new UIHooks(hookSystem);

		var entries = uiHooks.menu().entries();
		Assertions.assertThat(entries).hasSize(3);
		Assertions.assertThat(entries.get(0).getName()).isEqualTo("parent44");
		Assertions.assertThat(entries.get(1).getName()).isEqualTo("parent55");
		Assertions.assertThat(entries.get(2).getName()).isEqualTo("parent66");
	}
}
