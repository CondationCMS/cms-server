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
import com.condation.cms.api.content.ContentFormatRenderer;
import com.condation.cms.content.markdown.CMSMarkdown;
import com.condation.cms.content.markdown.Options;
import java.io.IOException;
import java.io.UncheckedIOException;
import org.jsoup.Jsoup;

/**
 *
 * @author t.marx
 */
public class CMSMarkdownRenderer implements ContentFormatRenderer {

	final Slugify slug = Slugify.builder().build();
	
	private final CMSMarkdown renderer;
	
	public CMSMarkdownRenderer() {
		this(new CMSMarkdown(Options.all()));
	}

	CMSMarkdownRenderer(CMSMarkdown renderer) {
		this.renderer = renderer;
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
			throw new UncheckedIOException(ex);
		}
	}

}
