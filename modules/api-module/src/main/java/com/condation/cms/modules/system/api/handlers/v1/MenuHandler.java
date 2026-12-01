package com.condation.cms.modules.system.api.handlers.v1;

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

import com.condation.cms.api.extensions.http.HttpHandler;
import com.condation.cms.api.utils.HTTPUtil;
import com.condation.cms.api.utils.RequestUtil;
import com.condation.cms.core.menu.MenuPresentation;
import static com.condation.cms.core.configuration.GSONProvider.GSON;
import com.condation.cms.modules.system.api.services.MenuApiService;
import java.util.List;
import java.util.Map;
import org.eclipse.jetty.http.HttpHeader;
import org.eclipse.jetty.io.Content;
import org.eclipse.jetty.server.Request;
import org.eclipse.jetty.server.Response;
import org.eclipse.jetty.util.Callback;

/** Read-only endpoints for stored menus that opt in to the public API. */
public class MenuHandler implements HttpHandler {

	private final MenuApiService service;

	public MenuHandler(MenuApiService service) {
		this.service = service;
	}

	@Override
	public boolean handle(Request request, Response response, Callback callback) throws Exception {
		String path = RequestUtil.getContentPath(request).replaceFirst("^api/v1/menus", "");
		if (path.isEmpty() || "/".equals(path)) {
			write(response, callback, service.list());
			return true;
		}

		String id = path.startsWith("/") ? path.substring(1) : path;
		if (id.endsWith("/")) {
			id = id.substring(0, id.length() - 1);
		}
		if (!id.matches("[a-zA-Z0-9][a-zA-Z0-9_-]*")) {
			error(response, callback, 404, "Menu not found");
			return true;
		}

		String current;
		try {
			current = currentParameter(request.getHttpURI().getQuery());
		} catch (IllegalArgumentException _) {
			error(response, callback, 400, "Invalid current parameter");
			return true;
		}
		var menu = service.get(id, current);
		if (menu.isPresent()) {
			write(response, callback, menu.get());
		} else {
			error(response, callback, 404, "Menu not found");
		}
		return true;
	}

	static String currentParameter(String query) {
		Map<String, List<String>> parameters = HTTPUtil.queryParameters(query);
		List<String> values = parameters.get("current");
		if (values == null) {
			return null;
		}
		if (values.size() != 1 || values.getFirst() == null) {
			throw new IllegalArgumentException("Invalid current parameter");
		}
		String current = values.getFirst();
		if (!current.trim().startsWith("/") || MenuPresentation.normalizeInternalUrl(current) == null) {
			throw new IllegalArgumentException("Invalid current parameter");
		}
		return current;
	}

	private static void error(Response response, Callback callback, int status, String message) {
		response.setStatus(status);
		write(response, callback, Map.of("status", status, "error", message));
	}

	private static void write(Response response, Callback callback, Object body) {
		response.getHeaders().put(HttpHeader.CONTENT_TYPE, "application/json; charset=utf-8");
		Content.Sink.write(response, true, GSON.toJson(body), callback);
	}
}
