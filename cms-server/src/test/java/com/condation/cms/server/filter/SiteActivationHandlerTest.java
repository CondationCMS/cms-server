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

import com.condation.cms.core.eventbus.DefaultEventBus;
import com.condation.cms.core.site.DefaultSiteActivationService;
import java.nio.file.Path;
import java.util.List;
import org.eclipse.jetty.server.Handler;
import org.eclipse.jetty.server.LocalConnector;
import org.eclipse.jetty.server.Request;
import org.eclipse.jetty.server.Response;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.handler.ContextHandler;
import org.eclipse.jetty.server.handler.ContextHandlerCollection;
import org.eclipse.jetty.util.Callback;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

class SiteActivationHandlerTest {

	@Test
	void handlesOnlyTheSelectedHost(@TempDir Path home) throws Exception {
		var sites = new DefaultSiteActivationService(home.resolve("disabled-sites.yaml"), new DefaultEventBus());
		var server = new Server();
		var connector = new LocalConnector(server);
		server.addConnector(connector);
		var contexts = new ContextHandlerCollection();
		for (String id : List.of("first", "second")) {
			var handler = new Handler.Abstract() {
				@Override
				public boolean handle(Request request, Response response, Callback callback) {
					response.setStatus(204);
					callback.succeeded();
					return true;
				}
			};
			var context = new ContextHandler(new SiteActivationHandler(handler, id, sites), "/");
			context.setVirtualHosts(List.of(id + ".test"));
			contexts.addHandler(context);
		}
		server.setHandler(contexts);
		try {
			server.start();
			var request = "GET /assets/example.css HTTP/1.1\r\nHost: %s.test\r\nConnection: close\r\n\r\n";
			sites.disable("first");
			assertThat(connector.getResponse(request.formatted("first"))).startsWith("HTTP/1.1 503").contains("no-store");
			assertThat(connector.getResponse(request.formatted("second"))).startsWith("HTTP/1.1 204");
			sites.enable("first");
			assertThat(connector.getResponse(request.formatted("first"))).startsWith("HTTP/1.1 204");
		} finally {
			server.stop();
		}
	}
}
