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
