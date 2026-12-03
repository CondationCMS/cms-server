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

import com.condation.cms.api.extensions.HttpRoutesExtensionPoint;
import com.condation.cms.api.extensions.Mapping;
import com.condation.cms.api.extensions.http.APIHandlerExtensionPoint;
import com.condation.cms.api.feature.features.ModuleManagerFeature;
import com.condation.cms.api.utils.RequestUtil;
import com.condation.modules.api.annotation.Extension;
import java.util.Optional;
import org.eclipse.jetty.http.pathmap.PathSpec;
import org.eclipse.jetty.server.Request;
import org.eclipse.jetty.server.Response;
import org.eclipse.jetty.util.Callback;

@Extension(HttpRoutesExtensionPoint.class)
public class ApiModuleRoutes extends HttpRoutesExtensionPoint {

	private static final String API_PREFIX = "/api";

	@Override
	public Mapping getMapping() {
		var mapping = new Mapping();
		mapping.add(PathSpec.from(API_PREFIX + "/*"), this::handle);
		return mapping;
	}

	private boolean handle(Request request, Response response, Callback callback) throws Exception {
		String path = "/" + RequestUtil.getContentPath(request);
		String route = path.length() == API_PREFIX.length() ? "/" : path.substring(API_PREFIX.length());
		var handler = getContext().get(ModuleManagerFeature.class).moduleManager()
				.extensions(APIHandlerExtensionPoint.class)
				.stream()
				.map(APIHandlerExtensionPoint::getMapping)
				.map(mapping -> mapping.getMatchingHandler(route, request.getMethod()))
				.flatMap(Optional::stream)
				.findFirst();

		return handler.isPresent() && handler.get().handle(request, response, callback);
	}
}
