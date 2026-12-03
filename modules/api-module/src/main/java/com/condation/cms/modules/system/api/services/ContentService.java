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

import com.condation.cms.api.db.ContentNode;
import com.condation.cms.api.Constants;
import com.condation.cms.api.repository.ContentRepository;
import com.condation.cms.api.ui.elements.ContentTypes;
import com.condation.cms.modules.system.api.helpers.NodeHelper;
import com.condation.cms.modules.system.api.helpers.WhitelistFilter;
import java.util.Optional;
import java.util.Set;
import org.eclipse.jetty.server.Request;

/**
 *
 * @author thorstenmarx
 */
public class ContentService {

	private final ContentRepository contentRepository;
	private final ContentTypes contentTypes;
	private final Set<String> legacyMetaWhiteList;

	public ContentService(ContentRepository contentRepository, Set<String> legacyMetaWhiteList) {
		this(contentRepository, new ContentTypes(), legacyMetaWhiteList);
	}

	public ContentService(ContentRepository contentRepository, ContentTypes contentTypes,
			Set<String> legacyMetaWhiteList) {
		this.contentRepository = contentRepository;
		this.contentTypes = contentTypes;
		this.legacyMetaWhiteList = Set.copyOf(legacyMetaWhiteList);
	}
	
	public Optional<ApiContentNode> resolve (String uri, Request request) {
		var resolved = resolveContentNode(uri);
		if (resolved.isEmpty()) {
			return Optional.empty();
		}
		
		final ContentNode node = resolved.get();
		
		return Optional.of(project(node, uri, request));
	}

	/** Applies the public field policy to a node returned by any API endpoint. */
	public ApiContentNode project(ContentNode node, Request request) {
		return project(node, NodeHelper.getPath(node), request);
	}

	private ApiContentNode project(ContentNode node, String path, Request request) {
		return new ApiContentNode(path, NodeHelper.getLinks(node, request),
				WhitelistFilter.applyWhitelist(node.data(), publishedFields(node)));
	}

	private Set<String> publishedFields(ContentNode node) {
		if (node.data().get(Constants.MetaFields.TEMPLATE) instanceof String template) {
			var pageTemplate = contentTypes.getPageTemplateByTemplate(template);
			if (pageTemplate.isPresent() && pageTemplate.get().api() != null) {
				return Set.copyOf(pageTemplate.get().api().fields());
			}
		}
		return legacyMetaWhiteList;
	}
	
	private Optional<ContentNode> resolveContentNode(String uri) {
		var requestUrl = uri.startsWith("/") ? uri : "/" + uri;
		var contentNode = contentRepository.findByUrl(requestUrl)
				.or(() -> contentRepository.get(uri));
		if (contentNode.isEmpty() || !contentRepository.isVisible(contentNode.get())) {
			return Optional.empty();
		}
		return contentNode;
	}
}
