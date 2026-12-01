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

import com.condation.cms.api.Constants;
import com.condation.cms.api.configuration.configs.CollectionConfiguration;
import com.condation.cms.api.configuration.configs.CollectionDefinition;
import com.condation.cms.api.db.Page;
import com.condation.cms.api.repository.CollectionRepository;
import com.condation.cms.api.ui.elements.CollectionType;
import com.condation.cms.api.ui.elements.ContentTypes;
import com.condation.cms.modules.system.api.helpers.WhitelistFilter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Public, explicitly configured views of collection metadata. */
public class CollectionService {

	private final CollectionRepository repository;
	private final ContentTypes contentTypes;
	private final CollectionConfiguration configuration;

	public CollectionService(CollectionRepository repository, ContentTypes contentTypes) {
		this(repository, contentTypes, new CollectionConfiguration(Map.of()));
	}

	public CollectionService(CollectionRepository repository, ContentTypes contentTypes,
			CollectionConfiguration configuration) {
		this.repository = repository;
		this.contentTypes = contentTypes;
		this.configuration = configuration == null
				? new CollectionConfiguration(Map.of()) : configuration;
	}

	public CollectionsResponse list() {
		var available = repository.names();
		var collections = contentTypes.getCollections().stream()
				.filter(type -> type.api() != null && available.contains(type.name())
						&& apiEnabled(type.name()))
				.sorted(Comparator.comparing(CollectionType::name))
				.map(type -> new CollectionSummary(type.name(), type.label()))
				.toList();
		return new CollectionsResponse(collections);
	}

	public Optional<Page<CollectionEntry>> page(String name, int page, int size) {
		var type = contentTypes.getCollection(name);
		if (type.isEmpty() || type.get().api() == null || !repository.exists(name)
				|| !apiEnabled(name)) {
			return Optional.empty();
		}
		var fields = Set.copyOf(type.get().api().fields());
		var query = repository.metadataQuery(name);
		query.orderby(Constants.MetaFields.TITLE).asc();
		var result = query.page(page, size);
		return Optional.of(new Page<>(
				result.getTotalItems(),
				result.getPageSize(),
				result.getTotalPages(),
				result.getPage(),
				result.getItems().stream()
						.map(item -> new CollectionEntry(
								item.id(), WhitelistFilter.applyWhitelist(item.meta(), fields)))
						.toList()));
	}

	private boolean apiEnabled(String name) {
		return configuration.collection(name).map(CollectionDefinition::apiEnabled).orElse(true);
	}

	public record CollectionSummary(String id, String label) {
	}

	public record CollectionsResponse(List<CollectionSummary> collections) {
	}

	public record CollectionEntry(String id, Map<String, Object> data) {
	}
}
