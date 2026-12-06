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

import com.condation.cms.api.Constants;
import static com.condation.cms.api.Constants.PATH_SEPARATOR;
import com.condation.cms.api.extensions.HttpRoutesExtensionPoint;
import com.condation.cms.api.extensions.Mapping;
import com.condation.cms.api.extensions.http.APIHandlerExtensionPoint;
import com.condation.cms.api.extensions.http.ApiHooks;
import com.condation.cms.api.feature.features.HookSystemFeature;
import com.condation.cms.api.feature.features.ModuleManagerFeature;
import com.condation.cms.api.request.RequestContext;
import com.condation.cms.api.utils.RequestUtil;
import com.condation.cms.extensions.http.JettyHttpHandlerWrapper;
import com.condation.cms.hooksystem.extensions.HttpHandlerWrapper;
import com.condation.modules.api.annotation.Extension;
import java.util.Map;
import java.util.Optional;
import org.eclipse.jetty.http.HttpStatus;
import org.eclipse.jetty.http.pathmap.PathSpec;
import org.eclipse.jetty.server.Request;
import org.eclipse.jetty.server.Response;
import org.eclipse.jetty.util.Callback;

@Extension(HttpRoutesExtensionPoint.class)
public class ApiModuleRoutes extends HttpRoutesExtensionPoint {

	private static final String API_PREFIX = PATH_SEPARATOR + "api";

	@Override
	public Mapping getMapping() {
		var mapping = new Mapping();
		mapping.add(PathSpec.from(API_PREFIX + PATH_SEPARATOR + "*"), this::handle);
		return mapping;
	}

	private boolean handle(Request request, Response response, Callback callback) throws Exception {
		String path = PATH_SEPARATOR + RequestUtil.getContentPath(request);
		boolean barePrefix = path.equals(API_PREFIX);
		String route = barePrefix ? PATH_SEPARATOR : path.substring(API_PREFIX.length());
		// Keep the legacy hook lookup for requests to /api without a trailing slash.
		String hookRoute = barePrefix ? request.getHttpURI().getPath() : route;
		if (!handleHookRoute(hookRoute, request, response, callback)
				&& !handleModuleRoute(route, request, response, callback)) {
			Response.writeError(request, response, callback, HttpStatus.NOT_FOUND_404);
		}
		return true;
	}

	private boolean handleHookRoute(String route, Request request, Response response, Callback callback) throws Exception {
		var requestContext = (RequestContext) request.getAttribute(Constants.REQUEST_CONTEXT_ATTRIBUTE_NAME);
		var routes = new HttpHandlerWrapper();
		requestContext.get(HookSystemFeature.class).hookSystem().doAction(ApiHooks.ROUTE, Map.of("apiRoutes", routes));
		var handler = routes.findHttpHandler(request.getMethod(), route);
		return handler.isPresent()
				&& new JettyHttpHandlerWrapper(handler.get().handler()).handle(request, response, callback);
	}

	private boolean handleModuleRoute(String route, Request request, Response response, Callback callback) throws Exception {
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
