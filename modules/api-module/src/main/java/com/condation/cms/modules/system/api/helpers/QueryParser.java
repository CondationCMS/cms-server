package com.condation.cms.modules.system.api.helpers;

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
import com.condation.cms.api.db.ContentQuery;
import com.condation.cms.api.db.Page;
import com.condation.cms.api.repository.ContentRepository;
import static com.condation.cms.core.configuration.GSONProvider.GSON;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public class QueryParser {

	private static final int DEFAULT_PAGE_SIZE = 20;
	private static final int MAX_PAGE_SIZE = 100;
	private static final String PAGE = "page";
	private static final String CONTENT_TYPE = "contentType";
	private static final String WHERE = "where";
	private static final String EXPRESSION = "expression";
	private static final String ORDER_BY = "orderby";

	public Page<ContentNode> parse(ContentRepository contentRepository, String jsonBody) {
		JsonElement root = JsonParser.parseString(jsonBody);
		if (!root.isJsonObject()) {
			throw new IllegalArgumentException("Query body must be an object");
		}
		JsonObject input = root.getAsJsonObject();
		Pagination pagination = pagination(input);
		ContentQuery<ContentNode> query = contentRepository.query();
		contentType(query, input);
		where(query, input);
		expression(query, input);
		orderBy(query, input);
		return query.page(pagination.page(), pagination.size());
	}

	private static Pagination pagination(JsonObject input) {
		long page = 1;
		long size = DEFAULT_PAGE_SIZE;
		if (input.has(PAGE)) {
			JsonObject value = object(input.get(PAGE), PAGE);
			if (value.has("number")) {
				page = positiveInteger(value.get("number"), "page.number", Integer.MAX_VALUE);
			}
			if (value.has("size")) {
				size = positiveInteger(value.get("size"), "page.size", MAX_PAGE_SIZE);
			}
		}
		return new Pagination(page, size);
	}

	private static void contentType(ContentQuery<ContentNode> query, JsonObject input) {
		if (input.has(CONTENT_TYPE)) {
			query.contentType(string(input.get(CONTENT_TYPE), CONTENT_TYPE));
		}
	}

	private static void where(ContentQuery<ContentNode> query, JsonObject input) {
		if (input.has(WHERE)) {
			if (!input.get(WHERE).isJsonArray()) {
				throw new IllegalArgumentException("where must be an array");
			}
			for (JsonElement entry : input.getAsJsonArray(WHERE)) {
				JsonObject clause = object(entry, "where clause");
				String field = string(clause.get("field"), "where.field");
				if (!clause.has("value")) {
					throw new IllegalArgumentException("where.value is required");
				}
				String operator = clause.has("operator")
						? string(clause.get("operator"), "where.operator") : "=";
				query.where(field, operator, GSON.fromJson(clause.get("value"), Object.class));
			}
		}
	}

	private static void expression(ContentQuery<ContentNode> query, JsonObject input) {
		if (input.has(EXPRESSION)) {
			query.expression(string(input.get(EXPRESSION), EXPRESSION));
		}
	}

	private static void orderBy(ContentQuery<ContentNode> query, JsonObject input) {
		if (input.has(ORDER_BY)) {
			JsonObject orderby = object(input.get(ORDER_BY), ORDER_BY);
			String field = string(orderby.get("field"), "orderby.field");
			String direction = orderby.has("direction")
					? string(orderby.get("direction"), "orderby.direction") : "asc";
			if ("desc".equalsIgnoreCase(direction)) {
				query.orderby(field).desc();
			} else if ("asc".equalsIgnoreCase(direction)) {
				query.orderby(field).asc();
			} else {
				throw new IllegalArgumentException("orderby.direction must be asc or desc");
			}
		}
	}

	private record Pagination(long page, long size) {}

	private static JsonObject object(JsonElement value, String name) {
		if (value == null || !value.isJsonObject()) {
			throw new IllegalArgumentException(name + " must be an object");
		}
		return value.getAsJsonObject();
	}

	private static String string(JsonElement value, String name) {
		if (value == null || !value.isJsonPrimitive()
				|| !value.getAsJsonPrimitive().isString()) {
			throw new IllegalArgumentException(name + " must be a string");
		}
		return value.getAsString();
	}

	private static long positiveInteger(JsonElement value, String name, long maximum) {
		if (value == null || !value.isJsonPrimitive()
				|| !value.getAsJsonPrimitive().isNumber()) {
			throw new IllegalArgumentException(name + " must be a positive integer");
		}
		try {
			long number = value.getAsBigDecimal().longValueExact();
			if (number < 1 || number > maximum) {
				throw new IllegalArgumentException(name + " is out of range");
			}
			return number;
		} catch (ArithmeticException _) {
			throw new IllegalArgumentException(name + " must be a positive integer");
		}
	}
}
