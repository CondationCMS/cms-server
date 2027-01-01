package com.condation.cms.content;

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

import com.condation.cms.api.content.ContentFormatRenderer;
import com.condation.cms.content.shortcodes.ShortCodeParser;
import org.apache.commons.jexl3.JexlBuilder;

/**
 *
 * @author t.marx
 */
public abstract class ContentBaseTest {
	
	private ShortCodeParser tagParser;
	
	public ShortCodeParser getTagParser () {
		if (tagParser == null) {
			tagParser = new ShortCodeParser(
					new JexlBuilder().cache(512).strict(true).silent(false).create()
			);
		}
		
		return tagParser;
	}
	
	public ShortCodeParser getTagParser(ContentFormatRenderer markdownRenderer) {
		return new ShortCodeParser(
			new JexlBuilder().cache(512).strict(true).silent(false).create(),
			markdownRenderer
		);
	}
}
