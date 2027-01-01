package com.condation.cms.core.configuration.properties;

/*-
 * #%L
 * CMS Core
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
import com.condation.cms.api.Constants;
import com.condation.cms.api.SiteProperties;
import com.condation.cms.api.MultisiteProperties;
import com.condation.cms.core.configuration.configs.SimpleConfiguration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.extern.slf4j.Slf4j;

/**
 *
 * @author t.marx
 */
@Slf4j
public class ExtendedSiteProperties implements SiteProperties {

	private final SimpleConfiguration configuration;
	private final String siteId;
	private final AtomicBoolean pipelineWarningLogged = new AtomicBoolean();

	public ExtendedSiteProperties(SimpleConfiguration configuration) {
		this(configuration, null);
	}

	public ExtendedSiteProperties(SimpleConfiguration configuration, String siteId) {
		this.configuration = configuration;
		this.siteId = siteId;
	}

	@Override
	public List<String> hostnames() {
		// "localhost"
		var hostname = configuration.getValue("hostname", String.class);

		if (hostname != null) {
			return List.of(hostname);
		}

		var hostnames = configuration.getList("hostname", String.class);
		if (hostnames != null && !hostnames.isEmpty()) {
			return hostnames;
		}

		return List.of("localhost");
	}

	@Override
	public Map<String, String> contentRenderers() {
		var renderers = new HashMap<String, String>();
		configuration.getMap("content.renderers").forEach((format, provider) -> {
			if (!(provider instanceof String name) || name.isBlank() || format.isBlank()) {
				throw new IllegalArgumentException("Invalid content.renderers." + format + " for site " + id());
			}
			renderers.put(format, name);
		});
		return Map.copyOf(renderers);
	}

	@Override
	public String markdownEngine() {
		return configuration.getString("markdown.engine", "system");
	}

	@Override
	public String contextPath() {
		return configuration.getString("context_path", "/");
	}

	@Override
	public String baseUrl() {
		return configuration.getString("baseurl", "");
	}

	@Override
	public String id() {
		return siteId != null ? siteId : configuration.getString("id", "default-site");
	}

	@Override
	public String theme() {
		return configuration.getString("theme");
	}

	@Override
	public String queryIndexMode() {
		return configuration.getString("index.query.mode", "PERSISTENT");
	}

	@Override
	public Locale locale() {
		if (configuration.get("locale") != null) {
			var value = configuration.get("locale");
			if (value instanceof Locale locale) {
				return locale;
			} else if (value instanceof String s) {
				// Erlaubt z.B. "de_DE" oder "en-US"
				String[] parts = s.split("[-_]");
				if (parts.length == 1) {
					return Locale.of(parts[0]);
				} else if (parts.length == 2) {
					return  Locale.of(parts[0], parts[1]);
				}
			}
		}
		return Locale.getDefault();
	}

	@Override
	public String language() {
		return locale().getLanguage();
	}

	@Override
	public String defaultContentType() {
		return configuration.getString("content.type", Constants.DEFAULT_CONTENT_TYPE);
	}

	@Override
	public List<String> legacyContentPipeline() {
		var pipeline = configuration.getList("content.pipeline", String.class);
		if (pipeline.isEmpty()) {
			return List.of();
		}
		boolean overridden = get("content.template") != null || get("content.shortcodes") != null;
		if (pipelineWarningLogged.compareAndSet(false, true)) {
			log.warn("Site '{}' uses deprecated content.pipeline ({}). Remove the list and configure "
					+ "content.template and content.shortcodes. The fixed order is content, template, shortCodes.",
					id(), overridden ? "ignored because switches are set" : "shortCodes runs once at the end when present");
		}
		return overridden ? List.of() : SiteProperties.normalizeLegacyPipeline(pipeline);
	}

	@Override
	public String cacheEngine() {
		return configuration.getString("cache.engine", Constants.DEFAULT_CACHE_ENGINE);
	}

	@Override
	public boolean spaEnabled() {
		return configuration.getBoolean("spa.enabled", false);
	}

	@Override
	public String templateEngine() {
		return configuration.getString("template.engine");
	}

	@Override
	public List<String> activeModules() {
		return configuration.getList("modules.active", String.class);
	}

	@Override
	public Object get(String field) {
		return configuration.get(field);
	}

	@Override
	public <T> T getOrDefault(String field, T defaultValue) {
		return (T) configuration.getOrDefault(field, defaultValue);
	}


	@Override
	public MultisiteProperties multisite() {
		return new MultisiteProperties(
				configuration.getString("multisite.group", ""),
				configuration.getMap("multisite.attributes"));
	}

}
