package com.condation.cms.api.extensions.http.routes;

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
import com.condation.cms.api.annotations.Route;
import com.condation.cms.api.extensions.HttpHandler;
import com.condation.cms.api.extensions.Mapping;
import com.condation.cms.api.utils.AnnotationsUtil;
import org.eclipse.jetty.http.pathmap.PathSpec;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.jetty.server.Request;
import org.eclipse.jetty.server.Response;
import org.eclipse.jetty.util.Callback;

@Slf4j
public class RoutesManager {

	private final Map<String, Mapping> mappingsByMethod = new HashMap<>();

	public Optional<HttpHandler> findFirst(String path, String method) {
		if (method == null) {
			return Optional.empty();
		}
		var mapping = mappingsByMethod.get(method.toUpperCase(Locale.ROOT));
		return mapping == null ? Optional.empty() : mapping.getMatchingHandler(path);
	}

	public void register(Object controller) {

		AnnotationsUtil.process(
				controller,
				Route.class,
				List.of(Request.class, Response.class, Callback.class), boolean.class)
				.forEach(cmsAnnotation -> {
					PathSpec pathSpec = PathSpec.from(cmsAnnotation.annotation().value());

					HttpHandler handler = (request, response, callback) -> {
						try {
							return cmsAnnotation.invoke(request, response, callback);
						} catch (Exception e) {
							log.error("", e);
							response.setStatus(500);
							return true;
						}
					};
					String method = cmsAnnotation.annotation().method().toUpperCase(Locale.ROOT);
					mappingsByMethod.computeIfAbsent(method, ignored -> new Mapping()).add(pathSpec, handler);
				});
	}
}
