package com.condation.cms.api.extensions;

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


import com.condation.cms.api.markdown.MarkdownRenderer;

/**
 *
 * @deprecated Register a {@link ContentFormatRendererProviderExtensionPoint} for format markdown.
 */
@SuppressWarnings("java:S1133") // Existing module service descriptors reference this exact class during migration.
@Deprecated(since = "9.0.1", forRemoval = false)
public abstract class MarkdownRendererProviderExtensionPoint extends AbstractExtensionPoint {

	public abstract  String getName ();
	public abstract MarkdownRenderer getRenderer ();
	
}
