package com.condation.cms.server.configs;

/*-
 * #%L
 * CMS Server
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

import com.condation.cms.api.content.ContentFormatRenderer;
import com.condation.cms.api.extensions.ContentFormatRendererProviderExtensionPoint;
import com.condation.cms.server.host.HtmlTestProvider;
import com.condation.cms.test.TestSiteProperties;
import com.condation.modules.api.ModuleManager;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class SiteContentFormatRenderersTest {

	private final ModuleManager modules = mock(ModuleManager.class);
	private final ContentFormatRenderer fallback = mock(ContentFormatRenderer.class);
	private final ContentFormatRenderer custom = mock(ContentFormatRenderer.class);

	private final ContentFormatRendererProviderExtensionPoint defaultProvider = provider("markdown", "fallback", fallback);

	private ContentFormatRendererProviderExtensionPoint provider(String format, String name) {
		return provider(format, name, custom);
	}

	private ContentFormatRendererProviderExtensionPoint provider(String format, String name, ContentFormatRenderer renderer) {
		var provider = mock(ContentFormatRendererProviderExtensionPoint.class);
		when(provider.getFormat()).thenReturn(format);
		when(provider.getName()).thenReturn(name);
		when(provider.getRenderer()).thenReturn(renderer);
		return provider;
	}

	private SiteContentFormatRenderers site(Map<String, String> selections) {
		var registry = new SiteContentFormatRenderers();
		registry.initialize(new TestSiteProperties(Map.of("markdown.engine", "fallback", "content.renderers", selections)), modules);
		return registry;
	}

	@Test
	void siteSelectionOverridesMarkdownEngineWithoutAffectingOtherSites() {
		var replacement = provider("markdown", "custom");
		when(modules.extensions(ContentFormatRendererProviderExtensionPoint.class))
				.thenReturn(List.of(defaultProvider, replacement, new HtmlTestProvider()));
		when(custom.render("input")).thenReturn("custom output");
		try (var first = site(Map.of()); var second = site(Map.of("markdown", "custom"))) {
			assertThat(first.getRenderer("markdown")).isSameAs(fallback);
			assertThat(second.getRenderer("markdown")).isSameAs(custom);
			assertThat(second.getRenderer("markdown").render("input")).isEqualTo("custom output");
			assertThat(first.getRenderer("html").excerpt("<b>Text</b>", 3)).isEqualTo("Tex");
			verify(replacement).getRenderer();
		}
		verify(fallback).close();
		verify(custom).close();
	}

	@Test
	void duplicateMissingOrAmbiguousProvidersFailBeforeConstruction() {
		var duplicate = provider("markdown", "fallback");
		var plain = provider("html", "plain");
		var alternate = provider("html", "other");
		when(modules.extensions(ContentFormatRendererProviderExtensionPoint.class))
				.thenReturn(List.of(defaultProvider, duplicate))
				.thenReturn(List.of(defaultProvider, plain))
				.thenReturn(List.of(defaultProvider, plain, alternate));
		assertThatThrownBy(() -> site(Map.of())).hasMessageContaining("Duplicate").hasMessageContaining("markdown/fallback");
		assertThatThrownBy(() -> site(Map.of("html", "missing"))).hasMessageContaining("html").hasMessageContaining("missing");
		assertThatThrownBy(() -> site(Map.of())).hasMessageContaining("plain").hasMessageContaining("other");
		verify(plain, never()).getRenderer();
	}

	@Test
	void providerErrorsPropagateAfterClosingPreviouslyCreatedRenderers() {
		var first = provider("a", "provider");
		var second = provider("b", "provider");
		var failure = new LinkageError("Missing renderer dependency");
		when(second.getRenderer()).thenThrow(failure);
		when(modules.extensions(ContentFormatRendererProviderExtensionPoint.class)).thenReturn(List.of(defaultProvider, first, second));

		assertThatThrownBy(() -> site(Map.of())).isSameAs(failure);
		verify(custom).close();
	}

	@Test
	void sharedInstancesCloseOnceAndPartiallyBuiltSitesReleaseResources() {
		var first = provider("a", "provider");
		var second = provider("b", "provider");
		when(modules.extensions(ContentFormatRendererProviderExtensionPoint.class)).thenReturn(List.of(defaultProvider, first, second));
		var registry = site(Map.of());
		registry.close();
		registry.close();
		verify(custom).close();
		when(second.getRenderer()).thenThrow(new IllegalStateException("failed"));
		assertThatThrownBy(() -> site(Map.of())).hasMessage("failed");
		verify(custom, times(2)).close();
	}
}
