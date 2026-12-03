package com.condation.cms.api.ui.elements;

/*-
 * #%L
 * CMS Api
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

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Metadata fields published by the read-only content API for a definition. */
public record ApiDefinition(List<String> fields) {

	public ApiDefinition {
		fields = fields == null ? List.of() : List.copyOf(fields);
	}

	static ApiDefinition fromMap(Object value) {
		if (!(value instanceof Map<?, ?> definition)) {
			return null;
		}
		List<String> fields = new ArrayList<>();
		if (definition.get("fields") instanceof Collection<?> entries) {
			for (Object entry : entries) {
				if (entry instanceof String field && !field.isBlank()) {
					fields.add(field);
				}
			}
		}
		return new ApiDefinition(fields);
	}
}
