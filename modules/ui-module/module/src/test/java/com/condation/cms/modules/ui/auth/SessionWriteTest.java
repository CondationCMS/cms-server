package com.condation.cms.modules.ui.auth;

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

import com.condation.cms.api.hooks.HookSystem;
import com.condation.cms.api.module.SiteModuleContext;
import com.condation.cms.api.request.RequestContext;
import com.condation.cms.auth.services.User;
import com.condation.cms.modules.ui.http.CompositeHttpHandler;
import com.condation.cms.modules.ui.http.HookHandler;
import com.condation.cms.modules.ui.http.RemoteCallHandler;
import com.condation.cms.modules.ui.http.UploadHandler;
import com.condation.cms.modules.ui.http.auth.CSRFHandler;
import com.condation.cms.modules.ui.http.auth.UIAuthHandler;
import com.condation.cms.modules.ui.services.RemoteMethodService;
import com.condation.cms.modules.ui.utils.CookieUtil;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.eclipse.jetty.server.Handler;
import org.eclipse.jetty.server.LocalConnector;
import org.eclipse.jetty.server.Request;
import org.eclipse.jetty.server.Response;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.util.Callback;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class SessionWriteTest {
	@TempDir
	Path directory;

	@Test
	void logoutBetweenHeadersAndBodyRejectsEveryWrite() throws Exception {
		var user = new User("editor", "hash", new String[]{"admin"});
		var sessions = new UISessionService("site", Duration.ofMinutes(30), Duration.ofHours(12),
				Clock.systemUTC(), name -> Optional.of(user), new AuthorizationService());
		var site = new SiteModuleContext();
		site.add(UISessionService.class, sessions);
		var rpc = mock(RemoteMethodService.class);
		var hooks = mock(HookSystem.class);
		var output = directory.resolve("assets");
		var server = new Server();
		var connector = new LocalConnector(server);
		server.addConnector(connector);
		server.setHandler(new Handler.Abstract() {
			@Override
			public boolean handle(Request request, Response response, Callback callback) throws Exception {
				var context = new RequestContext();
				var target = switch (request.getHttpURI().getPath()) {
					case "/rpc" -> new RemoteCallHandler(rpc, site, context);
					case "/hooks" -> new HookHandler(hooks);
					default -> new UploadHandler("/upload", output, false);
				};
				return new CompositeHttpHandler(List.of(
						new UIAuthHandler(site, context), new CSRFHandler(),
						(req, res, cb) -> {
							// Deterministically insert the other tab's logout after both initial checks.
							sessions.logout(CookieUtil.read(req, CookieUtil.MANAGER), null);
							return false;
						}, target)).handle(request, response, callback);
			}
		});
		server.start();
		try {
			for (var path : List.of("/rpc", "/hooks", "/upload")) {
				var login = sessions.beginLogin(null);
				var key = sessions.login(login, sessions.loginCsrf(login).orElseThrow(), null, user).orElseThrow();
				var upload = path.equals("/upload");
				var body = upload ? """
						--part\r
						Content-Disposition: form-data; name="file"; filename="test.svg"\r
						\r
						<svg xmlns="http://www.w3.org/2000/svg"/>\r
						--part--\r
						""" : "{}";
				var http = "POST " + path + " HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n"
						+ "Cookie: " + CookieUtil.MANAGER + "=" + key + "\r\n"
						+ "Content-Type: " + (upload ? "multipart/form-data; boundary=part" : "application/json")
						+ "\r\nContent-Length: " + body.length() + "\r\nX-CSRF-Token: %s\r\n\r\n" + body;
				assertThat(connector.getResponse(http.formatted("stale"))).as(path)
						.startsWith("HTTP/1.1 403").containsIgnoringCase("X-CSRF-Invalid: true");
				assertThat(connector.getResponse(http.formatted(sessions.csrf(key).orElseThrow())))
						.as(path).startsWith("HTTP/1.1 401");
			}
			verifyNoInteractions(rpc, hooks);
			assertThat(output).isEmptyDirectory();
			assertThat(directory.resolve(".condation-upload-work")).isEmptyDirectory();
		} finally {
			server.stop();
		}
	}
}
