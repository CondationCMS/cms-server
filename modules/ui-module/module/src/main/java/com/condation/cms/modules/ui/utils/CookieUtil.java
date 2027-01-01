package com.condation.cms.modules.ui.utils;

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
import com.condation.cms.api.feature.features.IsDevModeFeature;
import com.condation.cms.api.request.RequestContext;
import com.condation.cms.api.feature.features.SitePropertiesFeature;
import com.condation.cms.api.utils.HTTPUtil;
import java.util.Map;
import org.eclipse.jetty.http.HttpCookie;
import org.eclipse.jetty.server.Request;
import org.eclipse.jetty.server.Response;

/**
 *
 * @author thorstenmarx
 */
public final class CookieUtil {

	private CookieUtil() {
	}

	public static final String MANAGER = "cms-manager-session";
	public static final String LOGIN = "cms-manager-login";
	public static final String PREVIEW = "cms-preview-token";

	public static String read(Request request, String name) {
		var cookies = Request.getCookies(request).stream().filter(cookie -> name.equals(cookie.getName())).toList();
		return cookies.size() == 1 ? cookies.getFirst().getValue() : null;
	}

	public static String csrf(Request request) {
		var headers = request.getHeaders().getValuesList("X-CSRF-Token");
		return headers.size() == 1 ? headers.getFirst() : null;
	}

	public static String readPreview(Request request, RequestContext context) {
		return read(request, HTTPUtil.previewCookieName(context.get(SitePropertiesFeature.class).siteProperties()));
	}

	public static void set(Response response, String name, String value, RequestContext context) {
		Response.addCookie(response, cookie(name, value, context));
	}

	static HttpCookie cookie(String name, String value, RequestContext context) {
		var site = context.get(SitePropertiesFeature.class).siteProperties();
		String path = MANAGER.equals(name) || LOGIN.equals(name)
				? HTTPUtil.prependContext("/manager", site) : "/";
		boolean preview = PREVIEW.equals(name);
		if (preview) {
			path = site.contextPath().isEmpty() ? "/" : site.contextPath();
			name = HTTPUtil.previewCookieName(site);
		}
		HttpCookie cookie = HttpCookie.from(name, value == null ? "" : value, Map.of(
				HttpCookie.SAME_SITE_ATTRIBUTE, "Strict",
				HttpCookie.HTTP_ONLY_ATTRIBUTE, "true",
				HttpCookie.PATH_ATTRIBUTE, path));
		if (!context.has(IsDevModeFeature.class)) {
			cookie = HttpCookie.from(cookie, HttpCookie.SECURE_ATTRIBUTE, "true");
		}
		if (value == null || preview) {
			cookie = HttpCookie.from(cookie, HttpCookie.MAX_AGE_ATTRIBUTE, value == null ? "0" : "3600");
		}
		return cookie;
	}

	public static void clearLogin(Response response, RequestContext context) {
		set(response, LOGIN, null, context);
		set(response, "cms-token", null, context);
		set(response, "cms-refresh-token", null, context);
	}
}
