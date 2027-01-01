package com.condation.cms.content.pipeline;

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
import com.condation.cms.api.configuration.configs.SiteConfiguration;
import com.condation.cms.api.content.ContentFormatException;
import com.condation.cms.api.content.ContentPipelineSteps;
import com.condation.cms.api.feature.features.ConfigurationFeature;
import com.condation.cms.api.feature.features.ContentFormatRendererRegistryFeature;
import com.condation.cms.api.feature.features.TemplateEngineFeature;
import com.condation.cms.api.hooks.HookSystem;
import com.condation.cms.api.hooks.Hooks;
import com.condation.cms.api.request.RequestContext;
import com.condation.cms.api.template.TemplateEngine;
import com.condation.cms.content.RenderContext;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 *
 * @author thmar
 */
@Slf4j
@RequiredArgsConstructor
public class ContentPipeline {

	private final HookSystem hookSystem;
	private final RequestContext requestContext;
	private final TemplateEngine.Model model;
	
	protected void init(String path, Map<String, Object> meta) {
		var site = requestContext.get(ConfigurationFeature.class)
				.configuration().get(SiteConfiguration.class).siteProperties();
		var legacy = site.legacyContentPipeline();
		if (!legacy.isEmpty()) {
			registerLegacySteps(legacy, path, meta);
			return;
		}

		// Preserve the default hook slots when optional processing is toggled.
		registerRenderer(path, meta, 10);
		if (site.contentTemplateEnabled()) {
			registerTemplate(15);
		}
		if (site.contentShortcodesEnabled()) {
			registerShortcodes(20);
		}
	}

	private void registerLegacySteps(List<String> steps, String path, Map<String, Object> meta) {
		int priority = 10;
		boolean rendererRegistered = false;
		for (String processor : steps) {
			switch (processor) {
				case "markdown", ContentPipelineSteps.CONTENT -> {
					if (rendererRegistered) {
						continue;
					}
					registerRenderer(path, meta, priority);
					rendererRegistered = true;
					priority += 10;
				}
				case ContentPipelineSteps.SHORTCODES -> {
					registerShortcodes(priority);
					priority += 10;
				}
				case ContentPipelineSteps.TEMPLATE -> {
					registerTemplate(priority);
					priority += 10;
				}
				default -> log.debug("Ignoring unknown legacy pipeline step '{}'", processor);
			}
		}
	}

	private void registerRenderer(String path, Map<String, Object> meta, int priority) {
		String format = ContentFormatRendererRegistryFeature.formatOf(meta, path);
		var renderer = ContentFormatRendererRegistryFeature.resolve(requestContext, format, path);
		hookSystem.<String>registerFilter(Hooks.CONTENT_FILTER.hook(), ctx -> {
			try {
				return renderer.render(ctx.value());
			} catch (RuntimeException ex) {
				throw new ContentFormatException(path, format, ex);
			}
		}, priority);
	}

	private void registerTemplate(int priority) {
		hookSystem.<String>registerFilter(Hooks.CONTENT_FILTER.hook(), ctx -> processTemplate(ctx.value()), priority);
	}

	private void registerShortcodes(int priority) {
		hookSystem.<String>registerFilter(Hooks.CONTENT_FILTER.hook(), ctx -> processShortCodes(ctx.value()), priority);
	}

	public String process(String rawContent) {
		return hookSystem.doFilter(Hooks.CONTENT_FILTER.hook(), rawContent);
	}

	private String processShortCodes(String content) {
		return requestContext.get(RenderContext.class).shortCodes().replace(content, model.values, requestContext);
	}

	private String processTemplate(String content) {
		try {
			return requestContext.get(TemplateEngineFeature.class).templateEngine()
					.renderFromString(content, model);
		} catch (IOException ex) {
			log.error("", ex);
			return content;
		}
	}
}
