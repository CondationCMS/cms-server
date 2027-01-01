package com.condation.cms.api;

/*-
 * #%L
 * CMS Api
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


import static com.condation.cms.api.content.ContentPipelineSteps.CONTENT;
import static com.condation.cms.api.content.ContentPipelineSteps.SHORTCODES;
import static com.condation.cms.api.content.ContentPipelineSteps.TEMPLATE;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 *
 * @author t.marx
 */
public interface SiteProperties {
	
	public List<String> hostnames ();
	
	public String markdownEngine ();

	/** Explicit provider selections by body format, with legacy Markdown fallback handled by the site. */
	default Map<String, String> contentRenderers() {
		return Map.of();
	}
	
	public String contextPath ();
	
	public String baseUrl ();
	
	public String id ();
	
	public Object get (String field);
	
	public <T> T getOrDefault (String field, T defaultValue);
	
	public String theme ();

    @Deprecated(since = "8.3.0")
	public String queryIndexMode ();
	
	public Locale locale ();
	
	public String language();
	
	public String defaultContentType ();
	
	/** Effective body processing steps, including any legacy ordering during migration. */
	default List<String> contentPipeline() {
		var legacy = legacyContentPipeline();
		if (!legacy.isEmpty()) {
			return legacy;
		}
		if (contentTemplateEnabled()) {
			return contentShortcodesEnabled() ? List.of(CONTENT, TEMPLATE, SHORTCODES) : List.of(CONTENT, TEMPLATE);
		}
		return contentShortcodesEnabled() ? Constants.DEFAULT_CONTENT_PIPELINE : List.of(CONTENT);
	}

	default boolean contentTemplateEnabled() {
		return contentFlag("content.template", false);
	}

	default boolean contentShortcodesEnabled() {
		return contentFlag("content.shortcodes", true);
	}

	private boolean contentFlag(String key, boolean fallback) {
		var value = get(key);
		if (value == null) {
			return fallback;
		}
		if (value instanceof Boolean enabled) {
			return enabled;
		}
		throw new IllegalArgumentException("Expected a boolean for " + key + " on site " + id());
	}

	/** Empty for fixed processing. Explicit switches take precedence over a legacy list. */
	default List<String> legacyContentPipeline() {
		if (get("content.template") != null || get("content.shortcodes") != null) {
			return List.of();
		}
		return normalizeLegacyPipeline(getOrDefault("content.pipeline", List.of()));
	}

	/** Shortcode results are final HTML, even for sites using the deprecated pipeline list. */
	static List<String> normalizeLegacyPipeline(List<String> steps) {
		if (!steps.contains(SHORTCODES)) {
			return steps;
		}
		var ordered = new ArrayList<>(steps);
		ordered.removeIf(SHORTCODES::equals);
		ordered.add(SHORTCODES);
		return List.copyOf(ordered);
	}
	
	public String cacheEngine();
	
	public String templateEngine();

	public List<String> activeModules();
	
	public default boolean spaEnabled () {
		return false;
	}
	
	
	/**
	 * Multisite metadata for this site. Independent sites return an empty
	 * configuration by default so existing SiteProperties implementations remain
	 * compatible.
	 */
	public default MultisiteProperties multisite() {
		return MultisiteProperties.empty();
	}
}
