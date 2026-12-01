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
import static com.condation.cms.core.configuration.GSONProvider.GSON;
import com.condation.cms.modules.system.api.services.CollectionService;
import java.util.List;
import java.util.Map;
import org.eclipse.jetty.http.HttpHeader;
import org.eclipse.jetty.io.Content;
import org.eclipse.jetty.server.Request;
import org.eclipse.jetty.server.Response;
import org.eclipse.jetty.util.Callback;

/** Lists public collections and paginates their visible metadata. */
public class CollectionHandler implements HttpHandler {

	private static final int DEFAULT_PAGE_SIZE = 20;
	private static final int MAX_PAGE_SIZE = 100;
	private final CollectionService service;

	public CollectionHandler(CollectionService service) {
		this.service = service;
	}

	@Override
	public boolean handle(Request request, Response response, Callback callback) throws Exception {
		var path = RequestUtil.getContentPath(request).replaceFirst("api/v1/collections", "");
		if (path.isEmpty() || "/".equals(path)) {
			write(response, callback, service.list());
			return true;
		}

		var name = path.startsWith("/") ? path.substring(1) : path;
		if (name.endsWith("/")) {
			name = name.substring(0, name.length() - 1);
		}
		if (name.isEmpty() || name.contains("/")) {
			error(response, callback, 404, "Collection not found");
			return true;
		}

		try {
			var parameters = HTTPUtil.queryParameters(request.getHttpURI().getQuery());
			int page = positiveParameter(parameters, "page", 1, Integer.MAX_VALUE);
			int size = positiveParameter(parameters, "size", DEFAULT_PAGE_SIZE, MAX_PAGE_SIZE);
			var result = service.page(name, page, size);
			if (result.isEmpty()) {
				error(response, callback, 404, "Collection not found");
			} else {
				write(response, callback, result.get());
			}
		} catch (IllegalArgumentException exception) {
			error(response, callback, 400, "Invalid page or size parameter");
		}
		return true;
	}

	private static int positiveParameter(Map<String, List<String>> parameters, String name,
			int defaultValue, int maxValue) {
		var values = parameters.get(name);
		if (values == null) {
			return defaultValue;
		}
		if (values.size() != 1 || values.getFirst() == null) {
			throw new IllegalArgumentException(name);
		}
		int value = Integer.parseInt(values.getFirst());
		if (value < 1 || value > maxValue) {
			throw new IllegalArgumentException(name);
		}
		return value;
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
