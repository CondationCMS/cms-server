package com.condation.cms.modules.system.api.services;

/*-
 * #%L
 * CMS Api Module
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

import com.condation.cms.api.db.ContentQuery;
import com.condation.cms.api.db.Page;
import com.condation.cms.api.db.collection.CollectionItemMetadata;
import com.condation.cms.api.configuration.configs.CollectionConfiguration;
import com.condation.cms.api.configuration.configs.CollectionDefinition;
import com.condation.cms.api.repository.CollectionRepository;
import com.condation.cms.api.ui.elements.ApiDefinition;
import com.condation.cms.api.ui.elements.CollectionType;
import com.condation.cms.api.ui.elements.ContentTypes;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CollectionServiceTest {

	@Test
	void listsOnlyExplicitlyPublishedExistingCollections() {
		CollectionRepository repository = mock(CollectionRepository.class);
		when(repository.names()).thenReturn(Set.of("blog", "internal"));
		ContentTypes contentTypes = new ContentTypes();
		contentTypes.registerCollection(new CollectionType(
				"blog", "Blog", Map.of(), new ApiDefinition(List.of("title"))));
		contentTypes.registerCollection(new CollectionType("internal", "Internal", Map.of()));
		contentTypes.registerCollection(new CollectionType(
				"missing", "Missing", Map.of(), new ApiDefinition(List.of("title"))));

		CollectionService service = new CollectionService(repository, contentTypes);
		assertThat(service.list().collections())
				.containsExactly(new CollectionService.CollectionSummary("blog", "Blog"));
		assertThat(service.page("internal", 1, 20)).isEmpty();
		assertThat(service.page("missing", 1, 20)).isEmpty();
	}

	@Test
	void paginatesVisibleMetadataAndProjectsConfiguredFields() {
		CollectionRepository repository = mock(CollectionRepository.class);
		when(repository.names()).thenReturn(Set.of("blog"));
		when(repository.exists("blog")).thenReturn(true);
		@SuppressWarnings("unchecked")
		ContentQuery<CollectionItemMetadata> query = mock(ContentQuery.class);
		@SuppressWarnings("unchecked")
		ContentQuery.Sort<CollectionItemMetadata> sort = mock(ContentQuery.Sort.class);
		when(repository.metadataQuery("blog")).thenReturn(query);
		when(query.orderby("title")).thenReturn(sort);
		when(query.page(2, 1)).thenReturn(new Page<>(2, 1, 2, 2, List.of(
				new CollectionItemMetadata("item_2", "blog", "collections/blog/item_2.md",
						Map.of("title", "Blog item 2", "secret", "private", "status", "published")))));
		ContentTypes contentTypes = new ContentTypes();
		contentTypes.registerCollection(new CollectionType(
				"blog", "Blog", Map.of(), new ApiDefinition(List.of("title"))));

		var result = new CollectionService(repository, contentTypes).page("blog", 2, 1).orElseThrow();
		assertThat(result.getTotalItems()).isEqualTo(2);
		assertThat(result.getPage()).isEqualTo(2);
		assertThat(result.getItems()).containsExactly(
				new CollectionService.CollectionEntry("item_2", Map.of("title", "Blog item 2")));
		verify(sort).asc();
	}

	@Test
	void siteConfigurationCanHideACollectionPublishedByTheHook() {
		CollectionRepository repository = mock(CollectionRepository.class);
		when(repository.names()).thenReturn(Set.of("blog"));
		when(repository.exists("blog")).thenReturn(true);
		ContentTypes contentTypes = new ContentTypes();
		contentTypes.registerCollection(new CollectionType(
				"blog", "Blog", Map.of(), new ApiDefinition(List.of("title"))));
		CollectionConfiguration configuration = new CollectionConfiguration(Map.of(
				"blog", new CollectionDefinition("blog", null, null, false)));

		var service = new CollectionService(repository, contentTypes, configuration);
		assertThat(service.list().collections()).isEmpty();
		assertThat(service.page("blog", 1, 20)).isEmpty();
	}
}
