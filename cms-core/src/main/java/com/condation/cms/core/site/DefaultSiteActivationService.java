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

import com.condation.cms.api.eventbus.EventBus;
import com.condation.cms.api.eventbus.events.lifecycle.HostDisabledEvent;
import com.condation.cms.api.eventbus.events.lifecycle.HostEnabledEvent;
import com.condation.cms.api.site.SiteActivationService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import lombok.extern.slf4j.Slf4j;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

@Slf4j
public final class DefaultSiteActivationService implements SiteActivationService {

	private final Path file;
	private final EventBus events;
	private final Map<String, ReentrantReadWriteLock> locks = new ConcurrentHashMap<>();
	private volatile Set<String> disabled;

	public DefaultSiteActivationService(Path file, EventBus events) throws IOException {
		this.file = file;
		this.events = events;
		disabled = load();
	}

	private Set<String> load() throws IOException {
		if (Files.notExists(file)) {
			return Set.of();
		}
		var options = new LoaderOptions();
		options.setAllowDuplicateKeys(false);
		Object config = new Yaml(new SafeConstructor(options)).load(Files.readString(file));
		// An empty file, a missing key or "disabled:" without entries all mean: no disabled sites.
		if (config == null) {
			return Set.of();
		}
		if (!(config instanceof Map<?, ?> map)) {
			throw new IOException("Invalid disabled site list in " + file);
		}
		Object value = map.get("disabled");
		if (value == null) {
			return Set.of();
		}
		if (!(value instanceof List<?> ids)
				|| ids.stream().anyMatch(id -> !(id instanceof String text) || text.isBlank())) {
			throw new IOException("Invalid disabled site list in " + file);
		}
		return Set.copyOf(ids.stream().map(String.class::cast).toList());
	}

	@Override
	public Set<String> disabledSites() {
		return disabled;
	}

	@Override
	public boolean isEnabled(String siteId) {
		return !disabled.contains(siteId);
	}

	@Override
	public void enable(String siteId) throws IOException {
		setEnabled(siteId, true);
	}

	@Override
	public void disable(String siteId) throws IOException {
		setEnabled(siteId, false);
	}

	private ReentrantReadWriteLock lock(String siteId) {
		return locks.computeIfAbsent(siteId, _ -> new ReentrantReadWriteLock(true));
	}

	@Override
	public boolean runIfEnabled(String siteId, Runnable operation) {
		var read = lock(siteId).readLock();
		read.lock();
		try {
			if (!isEnabled(siteId)) {
				return false;
			}
			operation.run();
			return true;
		} finally {
			read.unlock();
		}
	}

	private void setEnabled(String siteId, boolean enabled) throws IOException {
		if (siteId.isBlank()) {
			throw new IllegalArgumentException("Missing site ID");
		}
		var write = lock(siteId).writeLock();
		write.lock();
		try {
			if (isEnabled(siteId) == enabled) {
				return;
			}
			persist(siteId, enabled);
			publish(siteId, enabled);
		} finally {
			write.unlock();
		}
	}

	// The new state is already persisted. A failing listener must not make the caller believe
	// the change did not happen, so listener failures are only logged.
	private void publish(String siteId, boolean enabled) {
		try {
			if (enabled) {
				events.syncPublish(new HostEnabledEvent(siteId));
			} else {
				events.syncPublish(new HostDisabledEvent(siteId));
			}
		} catch (RuntimeException e) {
			log.error("Listener failed for {} of site {}", enabled ? "enable" : "disable", siteId, e);
		}
	}

	// All sites share one file. Serialize only the read-modify-write step across sites.
	private synchronized void persist(String siteId, boolean enabled) throws IOException {
		var updated = new TreeSet<>(disabled);
		if (enabled) {
			updated.remove(siteId);
		} else {
			updated.add(siteId);
		}
		Files.createDirectories(file.getParent());
		var temp = Files.createTempFile(file.getParent(), "disabled-sites-", ".tmp");
		try {
			Files.writeString(temp, new Yaml().dump(Map.of("disabled", List.copyOf(updated))));
			Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			disabled = Set.copyOf(updated);
		} finally {
			Files.deleteIfExists(temp);
		}
	}
}
