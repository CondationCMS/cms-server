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

import com.github.slugify.Slugify;
import com.condation.cms.api.markdown.MarkdownRenderer;
import com.condation.cms.content.markdown.CMSMarkdown;
import com.condation.cms.content.markdown.CachedMarkdownRenderer;
import com.condation.cms.content.markdown.Options;
import com.condation.elements.cache.api.ICache;
import java.io.IOException;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;

/**
 * Cached implementation of MarkdownRenderer compatible with CMSMarkdownRenderer.
 * 
 * @author t.marx
 */
@Slf4j
public class CachedCMSMarkdownRenderer implements MarkdownRenderer {

	final Slugify slug = Slugify.builder().build();
	
	private final CachedMarkdownRenderer renderer;
	
	public CachedCMSMarkdownRenderer(ICache<String, String> cache) {
		this.renderer = new CachedMarkdownRenderer(new CMSMarkdown(Options.all()), cache);
	}
	
	public CachedCMSMarkdownRenderer(CMSMarkdown markdown, ICache<String, String> cache) {
		this.renderer = new CachedMarkdownRenderer(markdown, cache);
	}

	@Override
	public void close() {
	}

	@Override
	public String excerpt(String markdown, int length) {
		String content = render(markdown);
		String text = Jsoup.parse(content).text();

		if (text.length() <= length) {
			return text;
		} else {
			return text.substring(0, length);
		}
	}

	@Override
	public String render(String markdown) {
		try {
			return renderer.render(markdown);
		} catch (IOException ex) {
			log.error("", ex);
		}
		return markdown;
	}

	/**
	 * Clears the render cache.
	 */
	public void clearCache() {
		renderer.clearCache();
	}

	/**
	 * Invalidates a specific cache entry.
	 *
	 * @param markdown the markdown content to invalidate
	 */
	public void invalidate(String markdown) {
		renderer.invalidate(markdown);
	}

	/**
	 * Checks if a markdown content is cached.
	 *
	 * @param markdown the markdown content to check
	 * @return true if cached
	 */
	public boolean isCached(String markdown) {
		return renderer.isCached(markdown);
	}

	/**
	 * Returns the underlying delegate renderer.
	 *
	 * @return the wrapped CMSMarkdown instance
	 */
	public CMSMarkdown getDelegate() {
		return renderer.getDelegate();
	}

	/**
	 * Returns the cache instance.
	 *
	 * @return the ICache instance, or null if caching is disabled
	 */
	public ICache<String, String> getCache() {
		return renderer.getCache();
	}

}
