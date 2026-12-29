package com.condation.cms.server.filter;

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
import com.condation.cms.api.feature.features.SitePropertiesFeature;
import static org.mockito.Mockito.*;
import com.condation.cms.api.ServerContext;
import com.condation.cms.api.feature.features.AuthFeature;
import com.condation.cms.api.feature.features.IsPreviewFeature;
import com.condation.cms.api.request.RequestContext;
import org.eclipse.jetty.server.Handler;
import org.eclipse.jetty.server.LocalConnector;
import org.eclipse.jetty.server.Request;
import org.eclipse.jetty.server.Response;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.util.Callback;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PreviewModeTest {

	@Test
	void onlyExplicitDevPreviewWorksWithoutCredentials() throws Exception {
		boolean dev = ServerContext.IS_DEV;
		var server = new Server();
		var connector = new LocalConnector(server);
		server.addConnector(connector);
		var filter = new PreviewFilter(null);
		server.setHandler(new Handler.Abstract() {
			@Override
			public boolean handle(Request request, Response response, Callback callback) throws Exception {
				var context = new RequestContext();
				var site = mock(SiteProperties.class);
				when(site.contextPath()).thenReturn("/");
				context.add(SitePropertiesFeature.class, new SitePropertiesFeature(site));
				request.setAttribute(Constants.REQUEST_CONTEXT_ATTRIBUTE_NAME, context);
				filter.handle(request, response, callback);
				response.setStatus(context.has(AuthFeature.class) ? 500 : context.has(IsPreviewFeature.class) ? 204 : 403);
				callback.succeeded();
				return true;
			}
		});
		try {
			server.start();
			String request = "GET /?preview=%s HTTP/1.1\r\nHost: localhost\r\n\r\n";
			ServerContext.IS_DEV = false;
			assertThat(connector.getResponse(request.formatted("preview"))).startsWith("HTTP/1.1 403");
			assertThat(connector.getResponse(request.formatted("manager"))).startsWith("HTTP/1.1 403");
			assertThat(connector.getResponse(request.formatted("manager&preview-token=ignored"))).startsWith("HTTP/1.1 403");
			ServerContext.IS_DEV = true;
			assertThat(connector.getResponse(request.formatted("preview"))).startsWith("HTTP/1.1 204");
			assertThat(connector.getResponse(request.formatted("manager"))).startsWith("HTTP/1.1 403");
		} finally {
			ServerContext.IS_DEV = dev;
			server.stop();
		}
	}
}
