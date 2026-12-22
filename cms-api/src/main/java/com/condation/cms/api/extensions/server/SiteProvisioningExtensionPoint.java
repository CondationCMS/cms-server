package com.condation.cms.api.extensions.server;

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

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/** Supplies sites to a running server. Discovery must not start a checkout or schedule jobs. */
public abstract class SiteProvisioningExtensionPoint extends ServerExtensionPoint {

	public abstract String source();

	public abstract Set<String> siteIds() throws IOException;

	/**
	 * Make the requested site's files available synchronously before VHost initialization.
	 * <p>
	 * If this method throws, it must already have undone everything it set up (jobs, handles,
	 * partial checkouts): the server gets no {@link Preparation} and therefore cannot call
	 * {@link Preparation#rollback()}.
	 */
	public abstract Preparation prepare(String siteId) throws IOException;

	public interface Preparation {
		/** Directories supplied by this provider, including any site root under hosts/. */
		List<Path> folders();

		/** Register updates once the site has passed validation. */
		void start() throws IOException;

		/** Undo the jobs added by this attempt if registration fails. */
		void rollback();
	}
}
