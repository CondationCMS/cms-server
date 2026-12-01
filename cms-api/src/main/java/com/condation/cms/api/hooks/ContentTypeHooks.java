package com.condation.cms.api.hooks;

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

/** Hook names for registering content type definitions. */
public final class ContentTypeHooks {

	public static final String REGISTER = "system/contentTypes/register";

	/**
	 * @deprecated Register filters with {@link #REGISTER} instead. The legacy
	 * hook name remains an alias during migration.
	 */
	@SuppressWarnings("java:S1133") // The compatibility alias must remain during the migration period.
	@Deprecated(since = "8.4.0", forRemoval = false)
	public static final String REGISTER_LEGACY = "manager/contentTypes/register";

	private ContentTypeHooks() {
	}
}
