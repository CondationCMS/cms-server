package com.condation.cms.core.site;

/*-
 * #%L
 * CMS Core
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

import com.condation.cms.api.site.Site;
import com.condation.cms.api.site.SiteService;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 *
 * @author thmar
 */
public class DefaultSiteService implements SiteService {
	
	private final List<Site> sites = new CopyOnWriteArrayList<>();

	@Override
	public void add(Site site) {
		sites.add(site);
	}

	@Override
	public void remove(Site site) {
		sites.remove(site);
	}

	@Override
	public Stream<Site> sites() {
		return sites.stream();
	}
	
	
}
