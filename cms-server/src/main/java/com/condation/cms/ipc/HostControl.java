package com.condation.cms.ipc;

/*-
 * #%L
 * CMS Server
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

import com.condation.cms.api.site.SiteActivationService;
import com.condation.cms.server.host.VHostManager;
import java.io.IOException;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.Collectors;

public final class HostControl {

	private final SiteActivationService activation;
	private final List<String> offlineIds;
	private final VHostManager hosts;

	public HostControl(SiteActivationService activation, List<String> offlineIds) {
		this.activation = activation;
		this.offlineIds = offlineIds;
		this.hosts = null;
	}

	public HostControl(SiteActivationService activation, VHostManager hosts) {
		this.activation = activation;
		this.offlineIds = List.of();
		this.hosts = hosts;
	}

	public IPCResponse execute(Command command) throws IOException {
		var action = command.getCommand();
		if ("list_hosts".equals(action)) {
			return listHosts();
		}
		if (!(command.getHeader("host").orElse(null) instanceof String id) || id.isBlank()) {
			return IPCResponse.error("Missing site ID");
		}
		if (hosts != null && "enable_host".equals(action)) {
			return enableHost(id);
		}
		if (!knownSite(id, action)) {
			return IPCResponse.error("Unknown site: " + id);
		}
		switch (action) {
			case "enable_host" -> activation.enable(id);
			case "disable_host" -> {
				if (hosts != null) {
					hosts.disable(id);
				} else {
					activation.disable(id);
				}
			}
			case "status_host" -> { return IPCResponse.ok(status(id)); }
			default -> { return IPCResponse.error("Unknown host command"); }
		}
		return IPCResponse.ok(status(id));
	}

	private IPCResponse listHosts() throws IOException {
		if (hosts != null) {
			return IPCResponse.ok(hosts.discover().entrySet().stream()
					.map(entry -> status(entry.getKey()) + "\t" + entry.getValue())
					.collect(Collectors.joining("\n")));
		}
		var known = new TreeSet<>(offlineIds);
		known.addAll(activation.disabledSites());
		return IPCResponse.ok(known.stream().map(this::status).collect(Collectors.joining("\n")));
	}

	private boolean knownSite(String id, String action) throws IOException {
		if (offlineIds.contains(id) || activation.disabledSites().contains(id)) {
			return true;
		}
		return hosts != null && (hosts.registered(id)
				|| ("status_host".equals(action) && hosts.discover().containsKey(id)));
	}

	private IPCResponse enableHost(String id) {
		try {
			hosts.enable(id);
			return IPCResponse.ok(status(id));
		} catch (IOException e) {
			return IPCResponse.error(e.getMessage());
		}
	}

	private String status(String id) {
		if (hosts != null && !hosts.registered(id) && activation.isEnabled(id)) {
			return id + "\tunregistered";
		}
		return id + "\t" + (activation.isEnabled(id) ? "enabled" : "disabled");
	}
}
