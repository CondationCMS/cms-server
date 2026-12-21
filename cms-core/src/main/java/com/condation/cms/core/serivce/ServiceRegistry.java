package com.condation.cms.core.serivce;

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

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 *
 * @author t.marx
 */
public class ServiceRegistry {

	private static ServiceRegistry INSTANCE = null;

	public synchronized static ServiceRegistry getInstance() {

		if (INSTANCE == null) {
			INSTANCE = new ServiceRegistry();
		}

		return INSTANCE;
	}

	private final List<ServiceHolder<? extends Service>> services = new CopyOnWriteArrayList<>();
	
	private record ServiceHolder<T extends Service> (Class<T> serviceClass, T implementation, String site) {}
	
	private ServiceRegistry() {
	}

	public void removeSite(String id) {
		services.removeIf(service -> service.site.equals(id));
	}

	public void clear () {
		services.clear();
	}
	
	public <T extends Service> boolean has(final String site, final Class<T> serviceClass) {
		return services.stream().anyMatch(service -> service.site.equals(site) && service.serviceClass == serviceClass);
	}
	
	public <T extends Service> Optional<T> get(final String site, final Class<T> serviceClass) {
		return services.stream()
				.filter(service -> service.site.equals(site) && service.serviceClass == serviceClass)
				.map(service -> serviceClass.cast(service.implementation()))
				.findFirst();
	}
	
	public <T extends Service> void register(final String site, final Class<T> serviceClass, final T service) {
		this.services.add(new ServiceHolder(serviceClass, service, site));
	}
	
}
