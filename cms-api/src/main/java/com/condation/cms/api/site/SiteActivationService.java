package com.condation.cms.api.site;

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
import java.util.Set;

/**
 * Server-wide activation state shared by request handlers and server modules.
 * Use the site ID from the base site configuration for all operations.
 */
public interface SiteActivationService {

	boolean isEnabled(String siteId);

	/** Returns an immutable snapshot, including sites without a local checkout. */
	Set<String> disabledSites();

	void enable(String siteId) throws IOException;

	/** Waits for running operations on this site before returning. */
	void disable(String siteId) throws IOException;

	/**
	 * Runs work if enabled. Disabling the site waits for the operation to finish.
	 * Returns false if the work was skipped.
	 * The operation must not change the site's activation state.
	 */
	boolean runIfEnabled(String siteId, Runnable operation);
}
