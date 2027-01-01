package com.condation.cms.modules.system.markdown;

/*-
 * #%L
 * CMS System Modules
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
import java.time.Duration;

import com.condation.cms.api.cache.CacheManager;
import com.condation.cms.api.cache.ICache;
import com.condation.cms.api.extensions.ContentFormatRendererProviderExtensionPoint;
import com.condation.cms.api.feature.features.CacheManagerFeature;
import com.condation.cms.api.feature.features.ServerPropertiesFeature;
import com.condation.cms.api.content.ContentFormatRenderer;
import com.condation.cms.api.content.ContentFormatRendererRegistry;
import com.condation.cms.content.markdown.module.CMSMarkdownRenderer;
import com.condation.cms.content.markdown.module.CachedCMSMarkdownRenderer;
import com.condation.modules.api.annotation.Extension;

/**
 *
 * @author t.marx
 */
@Extension(value = ContentFormatRendererProviderExtensionPoint.class, cached = Extension.Caching.TRUE)
public class CMSMarkdownRendererProvider extends ContentFormatRendererProviderExtensionPoint {

	@Override
	public String getFormat() {
		return ContentFormatRendererRegistry.MARKDOWN;
	}

	@Override
	public String getName() {
		return "system";
	}

	@Override
	public ContentFormatRenderer getRenderer() {
		if (!"prod".equalsIgnoreCase(getContext().get(ServerPropertiesFeature.class).serverProperties().env())) {
			return new CMSMarkdownRenderer();
		}
		var cacheManager = getContext().get(CacheManagerFeature.class).cacheManager();
		ICache<String, String> cache = cacheManager.get(Constants.CacheNames.MARKDOWN,
				new CacheManager.CacheConfig(1000L, Duration.ofMinutes(15)));
		return new CachedCMSMarkdownRenderer(cache);
	}
}
