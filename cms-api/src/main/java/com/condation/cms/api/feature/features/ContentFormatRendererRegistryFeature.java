package com.condation.cms.api.feature.features;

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

import com.condation.cms.api.annotations.FeatureScope;
import com.condation.cms.api.content.ContentFormatException;
import com.condation.cms.api.content.ContentFormatRenderer;
import com.condation.cms.api.content.ContentFormatRendererRegistry;
import com.condation.cms.api.feature.Feature;
import com.condation.cms.api.request.RequestContext;
import java.util.Map;

@FeatureScope({FeatureScope.Scope.REQUEST, FeatureScope.Scope.MODULE})
public record ContentFormatRendererRegistryFeature(ContentFormatRendererRegistry registry) implements Feature {

	public static String formatOf(Map<String, Object> meta, String path) {
		Object value = meta.get("content") instanceof Map<?, ?> content && content.containsKey("format")
				? content.get("format") : ContentFormatRendererRegistry.MARKDOWN;
		if (!(value instanceof String format) || format.isBlank()) {
			throw new ContentFormatException(path, value, new IllegalArgumentException("Expected a non-empty format name"));
		}
		return format;
	}

	public static ContentFormatRenderer resolve(RequestContext context, String format, String path) {
		try {
			var feature = context.get(ContentFormatRendererRegistryFeature.class);
			if (feature != null) {
				return feature.registry().getRenderer(format);
			}
			// Compatibility with request contexts created by older clients.
			if (ContentFormatRendererRegistry.MARKDOWN.equals(format) && context.has(MarkdownRendererFeature.class)) {
				return context.get(MarkdownRendererFeature.class).markdownRenderer();
			}
			throw new IllegalArgumentException("No renderer registry available");
		} catch (IllegalArgumentException ex) {
			throw new ContentFormatException(path, format, ex);
		}
	}
}
