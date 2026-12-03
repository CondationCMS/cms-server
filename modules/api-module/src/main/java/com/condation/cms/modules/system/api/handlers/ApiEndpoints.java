package com.condation.cms.modules.system.api.handlers;

/*-
 * #%L
 * CMS Api Module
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

import com.condation.cms.api.annotations.Experimental;
import com.condation.cms.api.configuration.configs.SiteConfiguration;
import com.condation.cms.api.configuration.configs.CollectionConfiguration;
import com.condation.cms.modules.system.api.handlers.v1.ContentHandler;
import com.condation.cms.modules.system.api.handlers.v1.CollectionHandler;
import com.condation.cms.modules.system.api.handlers.v1.MenuHandler;
import com.condation.cms.api.extensions.http.APIHandlerExtensionPoint;
import com.condation.cms.api.extensions.http.PathMapping;
import com.condation.cms.api.feature.features.ConfigurationFeature;
import com.condation.cms.api.feature.features.HookSystemFeature;
import com.condation.cms.api.feature.features.InjectorFeature;
import com.condation.cms.api.feature.features.RepositoryFeature;
import com.condation.cms.api.hooks.ContentTypeHooks;
import com.condation.cms.api.ui.elements.ContentTypes;
import com.condation.cms.modules.system.api.services.ContentService;
import com.condation.cms.modules.system.api.services.CollectionService;
import com.condation.cms.modules.system.api.services.MenuApiService;
import com.condation.cms.api.menu.MenuService;
import com.condation.cms.modules.system.api.handlers.v1.NavigationHandler;
import com.condation.cms.modules.system.api.handlers.v1.QueryHandler;
import com.condation.modules.api.annotation.Extension;
import java.util.HashSet;
import java.util.List;
import org.eclipse.jetty.http.pathmap.PathSpec;

/**
 *
 * @author thmar
 */
@Experimental
@Extension(APIHandlerExtensionPoint.class)
public class ApiEndpoints extends APIHandlerExtensionPoint {

	@Override
	public PathMapping getMapping() {
		var mapping = new PathMapping();
		
		var siteProperties = getContext().get(ConfigurationFeature.class).configuration().get(SiteConfiguration.class).siteProperties();
		var whitelist = siteProperties.getOrDefault("api.whitelist", List.of(""));
		var contentRepository = getRequestContext().get(RepositoryFeature.class).contentRepository();
		var contentTypes = getRequestContext().get(HookSystemFeature.class)
				.hookSystem().doFilter(ContentTypeHooks.REGISTER, new ContentTypes());
		var contentService = new ContentService(contentRepository, contentTypes, new HashSet<>(whitelist));
		
		mapping.add(PathSpec.from("/v1/content/*"), 
				"GET", 
				new ContentHandler(contentService)
		);
		
		mapping.add(PathSpec.from("/v1/navigation/*"), 
				"GET", 
				new NavigationHandler(contentRepository, getRequestContext())
		);
		
		mapping.add(PathSpec.from("/v1/query"),
				"POST",
				new QueryHandler(contentRepository, contentService)
		);

		var collectionHandler = new CollectionHandler(new CollectionService(
				getRequestContext().get(RepositoryFeature.class).collectionRepository(),
				contentTypes,
				getContext().get(ConfigurationFeature.class).configuration().get(CollectionConfiguration.class)));
		mapping.add(PathSpec.from("/v1/collections"), "GET", collectionHandler);
		mapping.add(PathSpec.from("/v1/collections/*"), "GET", collectionHandler);

		var menuHandler = new MenuHandler(new MenuApiService(
				getRequestContext().get(InjectorFeature.class).injector().getInstance(MenuService.class),
				getRequestContext().get(HookSystemFeature.class).hookSystem()));
		mapping.add(PathSpec.from("/v1/menus"), "GET", menuHandler);
		mapping.add(PathSpec.from("/v1/menus/*"), "GET", menuHandler);

		return mapping;
	}
	
}
