package com.condation.cms.server.configs;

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


import com.condation.cms.api.Constants;
import com.condation.cms.api.SiteProperties;
import com.condation.cms.api.extensions.CacheProviderExtensionPoint;
import com.condation.elements.cache.LocalCacheProvider;
import com.condation.elements.cache.api.CacheManager;
import com.condation.elements.cache.api.CacheProvider;
import com.condation.elements.injector.api.Injector;
import com.condation.elements.injector.api.Module;
import com.condation.modules.api.ModuleManager;
import java.util.List;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;

/**
 *
 * @author t.marx
 */
@Slf4j
public class SiteGlobalModule implements Module {

	@Override
	public void register(Injector injector) {
		injector.register(CacheManager.class,
				i -> cacheManager(i.getInstance(CacheProvider.class))).singleton();
		injector.register(CacheProvider.class,
				i -> cacheProvider(i.getInstance(ModuleManager.class), i.getInstance(SiteProperties.class))).singleton();
		injector.register(SiteConfigInitializer.class, this::siteConfigInitializer).singleton();
	}
	
	public CacheManager cacheManager (CacheProvider cacheProvider) {
		return new CacheManager(cacheProvider);
	}
	
	public CacheProvider cacheProvider (ModuleManager moduleManager, SiteProperties siteProperties) {
		var cacheEngine = siteProperties.cacheEngine();
		if (Constants.DEFAULT_CACHE_ENGINE.equals(cacheEngine)) {
			return new LocalCacheProvider();
		}
		List<CacheProviderExtensionPoint> extensions = moduleManager.extensions(CacheProviderExtensionPoint.class);
		Optional<CacheProviderExtensionPoint> extOpt = extensions.stream().filter((ext) -> ext.getName().equals(cacheEngine)).findFirst();

		if (extOpt.isPresent()) {
			return extOpt.get().getCacheProvider();
		}
		return new LocalCacheProvider();
	}

	public SiteConfigInitializer siteConfigInitializer (Injector injector) {
		var configInitializer = new SiteConfigInitializer(injector);
		return configInitializer;
	}
}
