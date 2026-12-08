package com.condation.cms.filesystem;

/*-
 * #%L
 * CMS FileSystem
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

import com.condation.cms.api.db.Content;
import com.condation.cms.api.db.ContentNode;
import com.condation.cms.api.db.VariantSearchMode;
import com.condation.cms.api.feature.features.IsPreviewFeature;
import com.condation.cms.api.request.RequestContext;
import com.condation.cms.api.request.RequestContextScope;
import com.condation.cms.api.utils.FileUtils;
import com.condation.cms.filesystem.metadata.query.ExtendableQuery;
import com.condation.elements.events.api.EventBus;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.yaml.snakeyaml.Yaml;

/**
 *
 * @author t.marx
 */
public class PresistentFileSystemTest {

	static FileSystem fileSystem;
	static Content content;


	@BeforeAll
	static void setup() throws IOException {

		var eventBus = Mockito.mock(EventBus.class);

		fileSystem = new FileSystem("test-site", Path.of("src/test/resources"), eventBus, (file) -> {
			try {
				return new Yaml().load(Files.readString(file));
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		});
		fileSystem.init();
		fileSystem.getMetaData().addFile(
				"test/.variants/test1/summer/test1.md",
				Map.of(
						"name", "test1-summer",
						"title", "Superman Summer",
						"status", "published"
				),
				LocalDate.now()
		);

		content = new FileContent(fileSystem);
	}
	
	@AfterAll
	static void shutdown () throws IOException {
		fileSystem.shutdown();
		
		if (Files.exists(Path.of("src/test/resources/data"))) {
			FileUtils.deleteFolder(Path.of("src/test/resources/data"));
		}
	}

	@Test
	public void test_query() throws IOException {
		var nodes = fileSystem.query((node, i) -> node).where("featured", true).get();
		Assertions.assertThat(nodes).hasSize(2);
		
		nodes = fileSystem.query((node, i) -> node).expression("featured = true").get();
		Assertions.assertThat(nodes).hasSize(2);
	}

	@Test
	void test_query_canFilterVariants() {
		List<ContentNode> originals = inManagerContext(() -> fileSystem
				.query((node, i) -> node)
				.variants(VariantSearchMode.ORIGINAL)
				.get());
		List<ContentNode> variants = inManagerContext(() -> fileSystem
				.query((node, i) -> node)
				.variants(VariantSearchMode.VARIANT)
				.get());
		List<ContentNode> all = inManagerContext(() -> fileSystem
				.query((node, i) -> node)
				.variants(VariantSearchMode.ALL)
				.get());

		Assertions.assertThat(originals)
				.hasSize(3)
				.extracting(ContentNode::path)
				.doesNotContain("test/.variants/test1/summer/test1.md");
		Assertions.assertThat(variants)
				.singleElement()
				.extracting(ContentNode::path)
				.isEqualTo("test/.variants/test1/summer/test1.md");
		Assertions.assertThat(all).hasSize(originals.size() + variants.size());
	}
	
	@Test
	public void test_query_in() throws IOException {
		var nodes = fileSystem.query((node, i) -> node).whereIn("name", "test1", "test2").get();
		Assertions.assertThat(nodes).hasSize(2);
		
		nodes = fileSystem.query((node, i) -> node).expression("name IN ('test1', 'test2')").get();
		Assertions.assertThat(nodes).hasSize(2);
	}
	
	@Test
	public void test_query_not_in() throws IOException {
		var nodes = fileSystem.query((node, i) -> node).whereNotIn("name", "test1", "test2").get();
		Assertions.assertThat(nodes).hasSize(1);
		Assertions.assertThat(nodes.get(0).data().get("name")).isEqualTo("start");
		
		nodes = fileSystem.query((node, i) -> node).expression("name NOT IN ('test1', 'test2')").get();
		Assertions.assertThat(nodes).hasSize(1);
		Assertions.assertThat(nodes.get(0).data().get("name")).isEqualTo("start");
	}
	@Test
	public void test_query_contains() throws IOException {
		var nodes = fileSystem.query((node, i) -> node).whereContains("taxonomy.tags", "eins").get();
		Assertions.assertThat(nodes).hasSize(1);
		
		nodes = fileSystem.query((node, i) -> node).expression("taxonomy.tags CONTAINS ('eins')").get();
		Assertions.assertThat(nodes).hasSize(1);
	}
	
	@Test
	public void test_query_contains_not() throws IOException {
		var nodes = fileSystem.query((node, i) -> node).whereNotContains("taxonomy.tags", "eins").get();
		Assertions.assertThat(nodes).hasSize(1);
		
		nodes = fileSystem.query((node, i) -> node).expression("taxonomy.tags CONTAINS NOT ('eins')").get();
		Assertions.assertThat(nodes).hasSize(1);
	}
	
	@Test
	public void test_lt_lte() throws IOException {
		var nodes = fileSystem.query((node, i) -> node).where("number2", "<", 5).get();
		Assertions.assertThat(nodes).hasSize(0);
		
		nodes = fileSystem.query((node, i) -> node).where("number2", "lte", 5).get();
		Assertions.assertThat(nodes).hasSize(1);
		
		nodes = fileSystem.query((node, i) -> node).expression("number2 < 5").get();
		Assertions.assertThat(nodes).hasSize(0);
		
		nodes = fileSystem.query((node, i) -> node).expression("number2 <= 5").get();
		Assertions.assertThat(nodes).hasSize(1);
	}

	@Test
	public void test_query_with_start_uri() throws IOException {

		var nodes = fileSystem.query("/test", (node, i) -> node).where("featured", true).get();
		
		Assertions.assertThat(nodes).hasSize(1);
		Assertions.assertThat(nodes.getFirst().uri()).isEqualTo("test/test1.md");
	}
	
	@Test
	public void test_field_exists() throws IOException {

		var nodes = fileSystem.query("/test", (node, i) -> node).whereExists("keywords").get();
		
		Assertions.assertThat(nodes).hasSize(1);
		Assertions.assertThat(nodes.getFirst().uri()).isEqualTo("test/test1.md");
		
		nodes = fileSystem.query((node, i) -> node).whereExists("keywords").get();
		
		Assertions.assertThat(nodes).hasSize(2);
	}
	
	@Test
	public void test_custom_operation() throws IOException {

		var query = fileSystem.query((node, i) -> node);
		var nodes = query.get();
		Assertions.assertThat(nodes).hasSize(3);
		
		query = fileSystem.query((node, i) -> node);
		((ExtendableQuery)query).addCustomOperators("none", (value1, value2) -> false);
		nodes = query.where("featured", "none").get();
		Assertions.assertThat(nodes).hasSize(0);
	}

	@Test
	public void test_sorting() throws IOException {

		var nodes = fileSystem.query((node, i) -> node)
			.orderby("publish_date").asc()
			.get();
		
		Assertions.assertThat(nodes).hasSize(3);
		Assertions.assertThat(nodes.get(0).data().get("name")).isEqualTo("start");
		Assertions.assertThat(nodes.get(1).data().get("name")).isEqualTo("test1");
		Assertions.assertThat(nodes.get(2).data().get("name")).isEqualTo("test2");
		
		nodes = fileSystem.query((node, i) -> node)
			.orderby("publish_date").desc()
			.get();
		
		Assertions.assertThat(nodes).hasSize(3);
		Assertions.assertThat(nodes.get(0).data().get("name")).isEqualTo("test2");
		Assertions.assertThat(nodes.get(1).data().get("name")).isEqualTo("test1");
		Assertions.assertThat(nodes.get(2).data().get("name")).isEqualTo("start");
	}

	@Test
	public void test_sorting_page() throws IOException {

		var page = fileSystem.query((node, i) -> node)
			.orderby("publish_date").asc()
			.page(1, 10);
		
		Assertions.assertThat(page.getItems()).hasSize(3);
		Assertions.assertThat(page.getItems().get(0).data().get("name")).isEqualTo("start");
		Assertions.assertThat(page.getItems().get(1).data().get("name")).isEqualTo("test1");
		Assertions.assertThat(page.getItems().get(2).data().get("name")).isEqualTo("test2");
		
		page = fileSystem.query((node, i) -> node)
			.orderby("publish_date").desc()
			.page(1, 10);
		
		Assertions.assertThat(page.getItems()).hasSize(3);
		Assertions.assertThat(page.getItems().get(0).data().get("name")).isEqualTo("test2");
		Assertions.assertThat(page.getItems().get(1).data().get("name")).isEqualTo("test1");
		Assertions.assertThat(page.getItems().get(2).data().get("name")).isEqualTo("start");
	}
	
	@Test
	public void test_sorting_case_insensitive() throws IOException {

		var page = fileSystem.query((node, i) -> node)
			.orderby("sort_field").asc()
			.whereExists("sort_field")
			.page(1, 10);
		
		Assertions.assertThat(page.getItems()).hasSize(2);
		Assertions.assertThat(page.getItems().get(0).data().get("name")).isEqualTo("test2");
		Assertions.assertThat(page.getItems().get(1).data().get("name")).isEqualTo("test1");
		
		page = fileSystem.query((node, i) -> node)
			.orderby("sort_field").desc()
			.whereExists("sort_field")
			.page(1, 10);
		
		Assertions.assertThat(page.getItems()).hasSize(2);
		Assertions.assertThat(page.getItems().get(0).data().get("name")).isEqualTo("test1");
		Assertions.assertThat(page.getItems().get(1).data().get("name")).isEqualTo("test2");
	}

	@Test
	public void test_searchByTitle_matchesSingleWord() {
		List<ContentNode> nodes = content.searchByTitle("Superman");

		Assertions.assertThat(nodes).hasSize(1);
		Assertions.assertThat(nodes.get(0).data().get("name")).isEqualTo("test1");
	}

	@Test
	public void test_searchByTitle_matchesPrefix() {
		List<ContentNode> nodes = content.searchByTitle("Sup");

		Assertions.assertThat(nodes).hasSize(1);
		Assertions.assertThat(nodes.get(0).data().get("name")).isEqualTo("test1");
	}

	@Test
	public void test_searchByTitle_isCaseInsensitive() {
		List<ContentNode> nodes = content.searchByTitle("superman");

		Assertions.assertThat(nodes).hasSize(1);
		Assertions.assertThat(nodes.get(0).data().get("name")).isEqualTo("test1");
	}

	@Test
	public void test_searchByTitle_matchesDifferentNode() {
		List<ContentNode> nodes = content.searchByTitle("Ant Man");

		Assertions.assertThat(nodes).hasSize(1);
		Assertions.assertThat(nodes.get(0).data().get("name")).isEqualTo("test2");
	}

	@Test
	public void test_searchByTitle_noMatch() {
		List<ContentNode> nodes = content.searchByTitle("Batman");

		Assertions.assertThat(nodes).isEmpty();
	}

	@Test
	public void test_searchByTitle_blankInputMatchesAllPages() {
		List<ContentNode> nodes = content.searchByTitle("");

		Assertions.assertThat(nodes).hasSize(3);
	}

	@Test
	void test_searchByTitle_canSearchOnlyOriginals() {
		List<ContentNode> nodes = content.searchByTitle("Superman", VariantSearchMode.ORIGINAL);

		Assertions.assertThat(nodes)
				.singleElement()
				.satisfies(node -> {
					Assertions.assertThat(node.path()).isEqualTo("test/test1.md");
					Assertions.assertThat(node.data()).containsEntry("name", "test1");
				});
	}

	@Test
	void test_searchByTitle_canSearchOnlyVariants() {
		List<ContentNode> nodes = inManagerContext(() ->
				content.searchByTitle("Superman", VariantSearchMode.VARIANT));

		Assertions.assertThat(nodes)
				.singleElement()
				.satisfies(node -> {
					Assertions.assertThat(node.path())
							.isEqualTo("test/.variants/test1/summer/test1.md");
					Assertions.assertThat(node.data()).containsEntry("name", "test1-summer");
				});
	}

	@Test
	void test_searchByTitle_canSearchOriginalsAndVariants() {
		List<ContentNode> nodes = inManagerContext(() ->
				content.searchByTitle("Superman", VariantSearchMode.ALL));

		Assertions.assertThat(nodes).hasSize(2);
	}

	private List<ContentNode> inManagerContext(
			Supplier<List<ContentNode>> search
	) {
		var requestContext = new RequestContext();
		requestContext.add(
				IsPreviewFeature.class,
				new IsPreviewFeature(IsPreviewFeature.Mode.MANAGER)
		);
		return ScopedValue.where(RequestContextScope.REQUEST_CONTEXT, requestContext)
				.call(search::get);
	}

	@Test
	public void test_byUrl() throws IOException {
		var node = content.byUrl("/");

		Assertions.assertThat(node).isPresent();
		Assertions.assertThat(node.get().uri()).isEqualTo("index.md");

		node = content.byUrl("/test/test1");

		Assertions.assertThat(node).isPresent();
        Assertions.assertThat(node.get().uri()).isEqualTo("test/test1.md");
	}

	@Test
	public void test_listSectionEntriesUsesPagePath() {
		var page = fileSystem.contentBase().resolve("index.md");

		Assertions.assertThat(content.listSectionEntries(page))
				.singleElement()
				.extracting(node -> node.path())
				.isEqualTo("index.slot.item.md");
	}
}
