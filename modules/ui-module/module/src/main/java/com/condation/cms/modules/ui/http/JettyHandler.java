package com.condation.cms.modules.ui.http;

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
import com.condation.cms.api.extensions.HttpHandler;
import com.condation.cms.api.feature.FeatureContainer;
import com.condation.cms.api.feature.features.AuthFeature;
import com.condation.cms.api.feature.features.SitePropertiesFeature;
import com.condation.cms.api.request.RequestContext;
import com.condation.cms.api.utils.HTTPUtil;
import com.condation.cms.modules.ui.auth.UISessionService.Access;
import java.nio.charset.StandardCharsets;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.jetty.server.Request;
import org.eclipse.jetty.server.Response;
import org.eclipse.jetty.util.Callback;

/**
 *
 * @author t.marx
 */
@Slf4j
public abstract class JettyHandler implements HttpHandler {

	protected String getBody(Request request) {
		try (var inputStream = Request.asInputStream(request)) {

			return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
		} catch (Exception ex) {
			log.error("", ex);
		}
		return "";
	}

	// Use the checked manager account for this request, even if a preview set AuthFeature first.
	protected void authenticate(Request request, RequestContext context, Access access) {
		context.add(AuthFeature.class, new AuthFeature(access.user().username()));
		request.setAttribute(Access.class.getName(), access);
	}

	public static Access access(Request request) {
		return (Access) request.getAttribute(Access.class.getName());
	}

	protected static boolean unauthorized(Response response, Callback callback) {
		response.setStatus(401);
		callback.succeeded();
		return true;
	}

	protected String managerBaseURL(FeatureContainer featureContainer) {
		return managerURL("/manager", featureContainer);
	}
	
	protected String managerURL(String url, FeatureContainer featureContainer) {
		return HTTPUtil.prependContext(url, featureContainer.get(SitePropertiesFeature.class).siteProperties());
	}
}
