package com.condation.cms.content.markdown.module;

/*-
 * #%L
 * CMS Content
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

import com.condation.cms.api.cache.CacheManager;
import com.condation.cms.content.markdown.CMSMarkdown;
import com.condation.cms.api.feature.features.IsPreviewFeature;
import com.condation.cms.api.request.RequestContext;
import com.condation.cms.api.request.RequestContextScope;
import com.condation.cms.api.cache.ICache;
import com.condation.cms.core.cache.LocalCacheProvider;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import org.mockito.Mockito;
import java.time.Duration;

/**
 * Tests for cached CMS markdown renderer.
 */
public class CachedCMSMarkdownRendererTest {

	private CachedCMSMarkdownRenderer cachedRenderer;
	private CacheManager cacheManager;
	private ICache<String, String> cache;

	@BeforeEach
	public void setup() {
		cacheManager = new CacheManager(new LocalCacheProvider());

		cache = cacheManager.get("markdown-module-test",
			new CacheManager.CacheConfig(100L, Duration.ofMinutes(10)));
		cachedRenderer = new CachedCMSMarkdownRenderer(cache);
	}

	@Test
	void renderingFailurePropagatesOnceAndDoesNotPoisonTheCache() throws IOException {
		var failure = new IOException("Markdown read failed");
		var source = "input";
		var delegate = Mockito.mock(CMSMarkdown.class);
		Mockito.when(delegate.render(source)).thenThrow(failure).thenReturn("<p>input</p>");
		var renderer = new CachedCMSMarkdownRenderer(delegate, cache);

		Assertions.assertThatThrownBy(() -> renderer.render(source))
				.isInstanceOf(UncheckedIOException.class).cause().isSameAs(failure);
		Mockito.verify(delegate).render(source);
		Assertions.assertThat(cache.contains(source)).isFalse();
		Assertions.assertThat(renderer.render(source)).isEqualTo("<p>input</p>");
		Assertions.assertThat(cache.get(source)).isEqualTo("<p>input</p>");
	}

	@Test
	void uncachedRenderingFailureDoesNotReturnTheSource() throws IOException {
		var failure = new IOException("Markdown read failed");
		var delegate = Mockito.mock(CMSMarkdown.class);
		Mockito.when(delegate.render("input")).thenThrow(failure);
		var renderer = new CMSMarkdownRenderer(delegate);

		Assertions.assertThatThrownBy(() -> renderer.render("input"))
				.isInstanceOf(UncheckedIOException.class).cause().isSameAs(failure);
	}

	@Test
	void systemMarkdownKeepsHtmlAndExcerptWithAndWithoutCache() {
		for (var renderer : java.util.List.of(new CMSMarkdownRenderer(), cachedRenderer)) {
			String body = "Hello **world**!";
			Assertions.assertThat(renderer.render(body)).isEqualTo("<p>Hello <strong>world</strong>!</p>");
			Assertions.assertThat(renderer.excerpt(body, 100)).isEqualTo("Hello world!");
			Assertions.assertThat(renderer.excerpt(body, 7)).isEqualTo("Hello w");
		}
	}

	@Test
	void managerPreviewNeverReadsOrWritesPublicImageHtml() {
		var request = new RequestContext();
		request.add(IsPreviewFeature.class, new IsPreviewFeature(IsPreviewFeature.Mode.MANAGER));
		String body = "![alt](/image.png)";
		String html = cachedRenderer.render(body);
		Assertions.assertThat(html).doesNotContain("data-cms-ui-selector");
		ScopedValue.where(RequestContextScope.REQUEST_CONTEXT, request).run(() -> {
			Assertions.assertThat(cachedRenderer.render(body)).contains("data-cms-ui-selector");
			cachedRenderer.render("preview only");
		});
		Assertions.assertThat(cachedRenderer.render(body)).isEqualTo(html);
		Assertions.assertThat(cachedRenderer.isCached("preview only")).isFalse();
	}

	@Test
	public void testCacheHit() {
		String md = "# Hello World\n\nThis is a **test**.";

		// First call - cache miss, should render and cache
		String html1 = cachedRenderer.render(md);
		Assertions.assertThat(html1).contains("<h1");
		Assertions.assertThat(html1).contains("Hello World");
		Assertions.assertThat(cache.contains(md)).isTrue();

		// Second call - cache hit, should return same result
		String html2 = cachedRenderer.render(md);
		Assertions.assertThat(html2).isEqualTo(html1);
		Assertions.assertThat(cache.contains(md)).isTrue();
	}

	@Test
	public void testExcerpt() {
		String md = "# Title\n\nSome text here.";
		String excerpt = cachedRenderer.excerpt(md, 5);
		
		Assertions.assertThat(excerpt).isEqualTo("Title");
	}

}
