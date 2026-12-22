package com.condation.cms.templates;

/*-
 * #%L
 * CMS Templates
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

import com.condation.cms.templates.filter.impl.DateFilter;
import com.condation.cms.templates.filter.impl.DefaultFilter;
import com.condation.cms.templates.filter.impl.MarkdownFilter;
import com.condation.cms.templates.filter.impl.MinusFilter;
import com.condation.cms.templates.filter.impl.PlusFilter;
import com.condation.cms.templates.filter.impl.RawFilter;
import com.condation.cms.templates.filter.impl.UpperFilter;
import com.condation.cms.templates.tags.ElseIfTag;
import com.condation.cms.templates.tags.ElseTag;
import com.condation.cms.templates.tags.EndForTag;
import com.condation.cms.templates.tags.EndIfTag;
import com.condation.cms.templates.tags.macro.EndMacroTag;
import com.condation.cms.templates.tags.ForTag;
import com.condation.cms.templates.tags.IfTag;
import com.condation.cms.templates.tags.macro.ImportTag;
import com.condation.cms.templates.tags.layout.IncludeTag;
import com.condation.cms.templates.tags.macro.MacroTag;
import com.condation.cms.templates.tags.AssignTag;
import com.condation.cms.templates.tags.layout.BlockTag;
import com.condation.cms.templates.tags.layout.EndBlockTag;
import com.condation.cms.templates.tags.layout.ExtendsTag;
import com.condation.elements.cache.api.ICache;

/**
 *
 * @author t.marx
 */
public class TemplateEngineFactory {

	private TemplateConfiguration configuration;

	private TemplateEngineFactory(boolean devMode) {
		configuration = new TemplateConfiguration(devMode);
	}

	public static TemplateEngineFactory newInstance(TemplateLoader templateLoader, boolean devMode) {
		var factory = new TemplateEngineFactory(devMode);

		factory.configuration.setTemplateLoader(templateLoader);

		return factory;
	}

	public CMSTemplateEngine create() {

		if (!configuration.hasFilters()) {
			defaultFilters();
		}
		if (!configuration.hasTags()) {
			defaultTags();
		}

		return new CMSTemplateEngine(configuration);
	}

	public TemplateEngineFactory defaultTags() {
		configuration.registerTag(new IfTag())
				.registerTag(new ElseIfTag())
				.registerTag(new ElseTag())
				.registerTag(new EndIfTag())
				.registerTag(new ForTag())
				.registerTag(new EndForTag())
				.registerTag(new AssignTag())
				.registerTag(new MacroTag())
				.registerTag(new EndMacroTag())
				.registerTag(new IncludeTag())
				.registerTag(new ImportTag())
				.registerTag(new ExtendsTag())
				.registerTag(new BlockTag())
				.registerTag(new EndBlockTag());
		return this;
	}

	public TemplateEngineFactory defaultFilters() {
		configuration
				.registerFilter(MinusFilter.NAME, new MinusFilter())
				.registerFilter(PlusFilter.NAME, new PlusFilter())
				.registerFilter(DateFilter.NAME, new DateFilter())
				.registerFilter(UpperFilter.NAME, new UpperFilter())
				.registerFilter(RawFilter.NAME, new RawFilter())
				.registerFilter(DefaultFilter.NAME, new DefaultFilter())
				.registerFilter(MarkdownFilter.NAME, new MarkdownFilter());
		return this;
	}

	public TemplateEngineFactory devMode(boolean devMode) {
		configuration.setDevMode(devMode);
		return this;
	}

	public TemplateEngineFactory cache(ICache<String, Template> cache) {
		configuration.setCache(cache);
		return this;
	}
}
