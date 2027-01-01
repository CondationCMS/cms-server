package com.condation.cms.server.host;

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
import com.condation.cms.api.utils.NodeUtil;
import com.condation.modules.api.annotation.Extension;
import org.jsoup.Jsoup;

/** Loaded through the same module service descriptor as a third-party renderer. */
@Extension(ContentFormatRendererProviderExtensionPoint.class)
public class HtmlTestProvider extends ContentFormatRendererProviderExtensionPoint {
	@Override public String getFormat() { return "html"; }
	@Override public String getName() { return "plain"; }

	@Override
	public ContentFormatRenderer getRenderer() {
		return new ContentFormatRenderer() {
			@Override public String render(String content) { return content; }
			@Override public String excerpt(String content, int length) {
				return NodeUtil.elipsis(Jsoup.parse(content).text(), length);
			}
		};
	}
}
