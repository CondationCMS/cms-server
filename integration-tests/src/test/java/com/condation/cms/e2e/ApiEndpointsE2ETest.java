package com.condation.cms.e2e;

/*-
 * #%L
 * integration-tests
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

import com.condation.cms.api.utils.ServerUtil;
import com.condation.cms.auth.services.Realm;
import com.condation.cms.auth.services.UserService;
import com.condation.cms.test.e2e.CMSServerExtension;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(CMSServerExtension.class)
class ApiEndpointsE2ETest {

	private static final String SERVER_URL = System.getProperty("cms.test.baseUrl", "http://localhost:2020");
	private static final String BASE_URL = SERVER_URL + "/api/v1";
	private static final HttpClient CLIENT = HttpClient.newHttpClient();

	@Test
	void contentEndpointPublishesOnlyConfiguredFields() throws Exception {
		var response = get("/content/");
		assertThat(response.statusCode()).isEqualTo(200);
		var content = json(response);
		assertThat(content.has("_links")).isTrue();
		var data = content.getAsJsonObject("data");
		assertThat(data.keySet()).containsExactlyInAnyOrder("title", "description", "seo");
		assertThat(data.get("title").getAsString()).isEqualTo("Startpage");
		assertThat(data.getAsJsonObject("seo").keySet()).containsExactly("description");
		assertThat(get("/content/missing-page").statusCode()).isEqualTo(404);
	}

	@Test
	void queryEndpointPaginatesAndAppliesTheSameFieldPolicy() throws Exception {
		var response = post("/query", """
				{"where":[{"field":"title","value":"About"}],"page":{"number":1,"size":1}}
				""");
		assertThat(response.statusCode()).isEqualTo(200);
		var page = json(response);
		assertThat(page.get("pageSize").getAsInt()).isEqualTo(1);
		assertThat(page.get("totalItems").getAsInt()).isEqualTo(1);
		var item = page.getAsJsonArray("items").get(0).getAsJsonObject();
		assertThat(item.get("path").getAsString()).isEqualTo("/about");
		assertThat(item.getAsJsonObject("data").keySet()).contains("title")
				.doesNotContain("parent", "background_color", "status");
		assertThat(post("/query", "{}").statusCode()).isEqualTo(200);
		assertThat(json(post("/query", "{}")).get("pageSize").getAsInt()).isEqualTo(20);
		assertThat(post("/query", "{\"page\":{\"size\":101}}").statusCode()).isEqualTo(400);
	}

	@Test
	void collectionEndpointsPublishOnlyVisibleConfiguredEntries() throws Exception {
		var response = get("/collections");
		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(ids(json(response).getAsJsonArray("collections"))).contains("blog").doesNotContain("authors");

		response = get("/collections/blog?page=1&size=1");
		assertThat(response.statusCode()).isEqualTo(200);
		var page = json(response);
		assertThat(page.get("totalItems").getAsInt()).isEqualTo(2);
		assertThat(page.get("pageSize").getAsInt()).isEqualTo(1);
		var entry = page.getAsJsonArray("items").get(0).getAsJsonObject();
		assertThat(entry.get("id").getAsString()).isEqualTo("item_1");
		assertThat(entry.getAsJsonObject("data").keySet())
				.contains("title", "description", "publish_date")
				.doesNotContain("status");
		assertThat(get("/collections/authors").statusCode()).isEqualTo(404);
		assertThat(get("/collections/blog?size=101").statusCode()).isEqualTo(400);
	}

	@Test
	void menuAndNavigationEndpointsReturnPublicNavigation() throws Exception {
		var response = get("/menus");
		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(ids(json(response).getAsJsonArray("menus"))).contains("main");

		response = get("/menus/main?current=%2F");
		assertThat(response.statusCode()).isEqualTo(200);
		var menu = json(response);
		assertThat(menu.has("apiEnabled")).isFalse();
		var items = menu.getAsJsonArray("items");
		assertThat(items).hasSize(4);
		assertThat(items.get(0).getAsJsonObject().get("current").getAsBoolean()).isTrue();
		assertThat(get("/menus/missing").statusCode()).isEqualTo(404);

		response = get("/navigation/?start=.&depth=1");
		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(json(response).getAsJsonArray("nodes")).isNotEmpty();
	}

	@Test
	void apiIsUnavailableOnASiteWithoutTheApiModule() throws Exception {
		assertThat(getFromServer("/de/api/v1/content/").statusCode()).isEqualTo(404);
		assertThat(getFromServer("/de/api/ext-route").statusCode()).isEqualTo(404);
	}

	@Test
	void apiModuleServesJavaScriptRoutes() throws Exception {
		var response = getFromServer("/api/ext-route");
		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).isEqualTo("Hello from a JavaScript API route");
		assertThat(getFromServer("/api/unknown-route").statusCode()).isEqualTo(404);
	}

	@Test
	void apiRouteUsesSiteHttpAuthentication() throws Exception {
		var path = "/api/ext-route/private";
		var response = getFromServer(path);
		assertThat(response.statusCode()).isEqualTo(401);
		assertThat(response.headers().firstValue("WWW-Authenticate"))
				.hasValue("Basic realm=\"users\"");

		var users = new UserService(ServerUtil.getHome());
		var realm = Realm.of("users");
		var username = "api-routing-" + UUID.randomUUID();
		var password = UUID.randomUUID().toString();
		users.addUser(realm, username, password, new String[] {"manager"});
		try {
			var credentials = Base64.getEncoder().encodeToString((username + ":" + password).getBytes(StandardCharsets.UTF_8));
			var request = HttpRequest.newBuilder(URI.create(SERVER_URL + path))
					.timeout(Duration.ofSeconds(20))
					.header("Authorization", "Basic " + credentials)
					.GET().build();
			var authenticated = CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
			assertThat(authenticated.statusCode()).isEqualTo(200);
			assertThat(authenticated.body()).isEqualTo(username);
		} finally {
			users.removeUser(realm, username);
		}
	}

	@Test
	void sharedApiEndpointFromAnotherModuleIsAvailable() throws Exception {
		var response = getFromServer("/api/test-api");
		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).isEqualTo("CondationCMS test api");
	}

	@Test
	void managerAssetsAreServedOnTheSiteWithTheUiModule() throws Exception {
		var asset = "/manager/public/manager-login.js";
		for (var sitePath : List.of("", "/de")) {
			var response = getFromServer(sitePath + asset);
			assertThat(response.statusCode()).as(sitePath + asset).isEqualTo(200);
			assertThat(response.headers().firstValue("Content-Type").orElseThrow()).contains("javascript");
			assertThat(response.body()).contains("login");
		}
	}

	@Test
	void managerLoginRendersFromTheUiModule() throws Exception {
		for (var sitePath : List.of("", "/de")) {
			var path = sitePath + "/manager/login";
			var response = getFromServer(path);
			assertThat(response.statusCode()).as(path).isEqualTo(200);
			assertThat(response.body())
					.contains("id=\"loginForm\"", sitePath + "/manager/public/manager-login.js")
					.doesNotContainPattern("<button\\b[^>]*id=\"signInButton\"[^>]*\\bdisabled\\b");
		}
	}

	@Test
	void publishedContentIsServedOnASiteWithoutTheUiModule() throws Exception {
		var response = getFromServer("/perf/");
		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).contains("empty for performance tests");
	}

	@Test
	void managerSessionRoundTrip() throws Exception {
		var users = new UserService(ServerUtil.getHome());
		var realm = Realm.of("manager-users");
		String username = "editor-" + UUID.randomUUID();
		String password = UUID.randomUUID().toString();
		users.addUser(realm, username, password, new String[]{"admin"});
		try {
			var login = getFromServer("/manager/login");
			String anonymous = cookie(login, "cms-manager-login");
			String challenge = extract(login.body(), "csrf: '([\\w-]+)'");
			String credentials = """
					{"command":"login","data":{"username":"%s","password":"%s"}}
					""".formatted(username, password);
			assertThat(send("/manager/login.action", anonymous, null, credentials).statusCode()).isEqualTo(403);
			assertThat(send("/manager/login.action", anonymous, challenge, credentials.replace(password, "wrong")).body())
					.contains("\"error\"");
			var success = send("/manager/login.action", anonymous + "; cms-manager-session=fixed", challenge, credentials);
			assertThat(success.body()).contains("\"ok\"");
			String manager = cookie(success, "cms-manager-session");
			String preview = cookie(success, "cms-preview-token");
			assertThat(manager).matches("cms-manager-session=[a-zA-Z0-9_-]{43}");
			assertThat(send("/manager/login.action", anonymous, challenge, credentials).statusCode()).isEqualTo(403);
			var page = send("/manager/index.html", manager, null, null);
			assertThat(page.statusCode()).isEqualTo(200);
			String csrf = extract(page.body(), "name=\"csrf-token\" content=\"([\\w-]+)\"");
			assertThat(csrf).isNotEqualTo(challenge);
			assertThat(page.body()).doesNotContain(manager.split("=")[1]);
			String rpc = """
					{"method":"manager.content.shortCodes","parameters":{}}
					""";
			assertManagerEndpoints(manager, preview, csrf, challenge, rpc);
			assertManagerUpload(manager, csrf, username);
			assertPreviewAndLogout(manager, preview, csrf, rpc);
		} finally {
			users.removeUser(realm, username);
		}
	}

	private void assertManagerEndpoints(String manager, String preview, String csrf, String challenge, String rpc) throws Exception {
		for (String invalid : List.of("cms-manager-session=fixed", "cms-token=old; cms-refresh-token=old",
				manager + "; " + manager, preview.replace("cms-preview-token", "cms-manager-session"))) {
			assertThat(send("/manager/rpc", invalid, csrf, rpc).statusCode()).isEqualTo(401);
		}
		assertThat(send("/de/manager/rpc", manager, csrf, rpc).statusCode()).isEqualTo(401);
		for (String path : List.of("rpc", "upload", "upload2", "hooks", "actions/test", "logout", "activity")) {
			assertThat(send("/manager/" + path, manager, null, rpc).statusCode()).as(path).isEqualTo(403);
			assertThat(send("/manager/" + path, manager, challenge, rpc).statusCode()).as(path).isEqualTo(403);
		}
		assertThat(send("/manager/rpc", manager, csrf, rpc).body()).contains("\"result\"");
		assertThat(send("/manager/hooks", manager, csrf, "{\"hook\":\"session.test\",\"parameters\":{}}").body())
				.contains("session.test");
		assertThat(send("/manager/activity", manager, csrf, "").statusCode()).isEqualTo(204);
		assertThat(send("/manager/logout", manager, null, null).statusCode()).isEqualTo(405);
	}

	private void assertManagerUpload(String manager, String csrf, String username) throws Exception {
		var multipart = "--part\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + username + ".svg\"\r\n"
				+ "Content-Type: image/svg+xml\r\n\r\n<svg xmlns=\"http://www.w3.org/2000/svg\"/>\r\n--part--\r\n";
		var upload = HttpRequest.newBuilder(URI.create(SERVER_URL + "/manager/upload"))
				.timeout(Duration.ofSeconds(20)).header("Cookie", manager).header("X-CSRF-Token", csrf)
				.header("Content-Type", "multipart/form-data; boundary=part")
				.POST(HttpRequest.BodyPublishers.ofString(multipart)).build();
		var uploaded = CLIENT.send(upload, HttpResponse.BodyHandlers.ofString());
		assertThat(uploaded.statusCode()).isEqualTo(200);
		assertThat(uploaded.body()).contains(".svg");
	}

	private void assertPreviewAndLogout(String manager, String preview, String csrf, String rpc) throws Exception {
		String url = "/?preview=manager&preview-token=" + preview.split("=")[1];
		assertThat(getFromServer(url).headers().allValues("Set-Cookie"))
				.noneMatch(value -> value.startsWith("cms-preview-token="));
		String variant = "/?preview=manager&variant=summer";
		assertThat(getFromServer(url + "&variant=summer").body()).doesNotContain("Summer time");
		assertThat(send(variant, preview, null, null).body()).contains("Summer time");
		assertThat(send(variant + "&preview-token=invalid", preview, null, null).body()).contains("Summer time");
		assertThat(getFromServer(variant).body()).doesNotContain("Summer time");
		var logout = send("/manager/logout", manager, csrf, "");
		assertThat(logout.statusCode()).isEqualTo(204);
		assertThat(logout.headers().allValues("Set-Cookie")).anyMatch(value ->
				value.startsWith("cms-manager-session=") && (value.contains("Max-Age=0") || value.contains("Expires=Thu, 01 Jan 1970")) && value.contains("Path=/manager"));
		assertThat(send("/manager/rpc", manager, csrf, rpc).statusCode()).isEqualTo(401);
		assertThat(send("/manager/index.html", manager, null, null).statusCode()).isEqualTo(302);
		assertThat(send(variant, preview, null, null).body()).doesNotContain("Summer time");
		assertThat(getFromServer(url).headers().allValues("Set-Cookie"))
				.noneMatch(value -> value.startsWith("cms-preview-token="));
	}

	@Test
	void accountUpdateRequiresMatchingCsrfAndRevokesBothSessions() throws Exception {
		var users = new UserService(ServerUtil.getHome());
		var realm = Realm.of("manager-users");
		String username = "update-" + UUID.randomUUID();
		String password = UUID.randomUUID().toString();
		users.addUser(realm, username, password, new String[]{"admin"});
		try {
			var managers = new ArrayList<String>();
			var tokens = new ArrayList<String>();
			for (int i = 0; i < 2; i++) {
				var login = getFromServer("/manager/login");
				var success = send("/manager/login.action", cookie(login, "cms-manager-login"),
						extract(login.body(), "csrf: '([\\w-]+)'"), """
						{"command":"login","data":{"username":"%s","password":"%s"}}
						""".formatted(username, password));
				String manager = cookie(success, "cms-manager-session");
				managers.add(manager);
				var page = send("/manager/", manager, null, null);
				tokens.add(extract(page.body(), "name=\"csrf-token\" content=\"([\\w-]+)\""));
			}
			String update = """
					{"method":"access.users.update","parameters":{"username":"%s","roles":["admin"],"mail":"editor@example.org"}}
					""".formatted(username);
			assertThat(send("/manager/rpc", managers.getFirst(), tokens.getLast(), update).statusCode()).isEqualTo(403);
			assertThat(send("/manager/rpc", managers.getFirst(), tokens.getFirst(), update).body()).contains("\"result\"");
			assertThat(users.byUsername(realm, username).orElseThrow().data()).containsEntry("mail", "editor@example.org");
			for (String manager : managers) {
				assertThat(send("/manager/", manager, null, null).statusCode()).isEqualTo(302);
			}
		} finally {
			users.removeUser(realm, username);
		}
	}

	private static String extract(String text, String regex) {
		var matcher = Pattern.compile(regex).matcher(text);
		assertThat(matcher.find()).as(regex).isTrue();
		return matcher.group(1);
	}

	private static String cookie(HttpResponse<String> response, String name) {
		return response.headers().allValues("Set-Cookie").stream()
				.filter(value -> value.startsWith(name + "=")).findFirst().orElseThrow().split(";")[0];
	}

	private static HttpResponse<String> send(String path, String cookies, String csrf, String body) throws Exception {
		var request = HttpRequest.newBuilder(URI.create(SERVER_URL + path))
				.timeout(Duration.ofSeconds(20)).header("Cookie", cookies);
		if (csrf != null) request.header("X-CSRF-Token", csrf);
		if (body != null) request.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body));
		return CLIENT.send(request.build(), HttpResponse.BodyHandlers.ofString());
	}

	private static HttpResponse<String> getFromServer(String path) throws Exception {
		var request = HttpRequest.newBuilder(URI.create(SERVER_URL + path))
				.timeout(Duration.ofSeconds(20))
				.GET().build();
		return CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
	}

	private static List<String> ids(JsonArray values) {
		List<String> ids = new ArrayList<>();
		values.forEach(value -> ids.add(value.getAsJsonObject().get("id").getAsString()));
		return ids;
	}

	private static HttpResponse<String> get(String path) throws Exception {
		var request = HttpRequest.newBuilder(URI.create(BASE_URL + path))
				.timeout(Duration.ofSeconds(20))
				.GET().build();
		return CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
	}

	private static HttpResponse<String> post(String path, String body) throws Exception {
		var request = HttpRequest.newBuilder(URI.create(BASE_URL + path))
				.timeout(Duration.ofSeconds(20))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(body)).build();
		return CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
	}

	private static JsonObject json(HttpResponse<String> response) {
		return JsonParser.parseString(response.body()).getAsJsonObject();
	}
}
