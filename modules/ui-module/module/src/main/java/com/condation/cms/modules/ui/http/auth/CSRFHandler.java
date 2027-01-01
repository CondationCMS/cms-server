package com.condation.cms.modules.ui.http.auth;

/*-
 * #%L
 * UI Module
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
import com.condation.cms.modules.ui.http.JettyHandler;
import com.condation.cms.modules.ui.utils.CookieUtil;
import org.eclipse.jetty.server.Request;
import org.eclipse.jetty.server.Response;
import org.eclipse.jetty.util.Callback;

/**
 *
 * @author thorstenmarx
 */
public class CSRFHandler extends JettyHandler {

	@Override
	public boolean handle(Request request, Response response, Callback callback) {

		if ("GET".equals(request.getMethod()) || "HEAD".equals(request.getMethod())) return false;
		if (!access(request).csrf().equals(CookieUtil.csrf(request))) {
			response.getHeaders().put("X-CSRF-Invalid", "true");
			response.setStatus(403);
			callback.succeeded();
			return true;
		}

		return false;
	}

}
