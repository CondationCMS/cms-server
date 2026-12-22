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

import com.condation.cms.api.IPCProperties;
import com.condation.cms.api.eventbus.Event;
import com.condation.cms.api.eventbus.events.RepoCheckoutEvent;
import com.condation.cms.api.eventbus.events.lifecycle.ReIndexHostEvent;
import com.condation.cms.api.eventbus.events.lifecycle.ReloadHostEvent;
import com.condation.cms.api.eventbus.events.lifecycle.ServerShutdownInitiated;
import java.io.IOException;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RequiredArgsConstructor
public class IPCProtocol {

	private final Consumer<Event> eventConsumer;
	private final IPCProperties properties;
	private final HostControl hosts;
	private final IPCCommands ipcCommands = new IPCCommands();

	public IPCResponse processInput(String input) {
		var command = ipcCommands.parse(input).orElse(null);
		if (command == null || command.getCommand() == null) {
			return IPCResponse.error("Invalid command");
		}
		if (properties.password().isPresent() && !command.getHeader("ipc.auth").equals(properties.password())) {
			return IPCResponse.error("Unauthorized IPC call");
		}
		try {
			switch (command.getCommand()) {
				case "enable_host", "disable_host", "status_host", "list_hosts" -> {
					return hosts.execute(command);
				}
				case "shutdown" -> eventConsumer.accept(new ServerShutdownInitiated());
				case "reload_host", "reindex_host" -> {
					if (!(command.getHeader("host").orElse(null) instanceof String id) || id.isBlank()) {
						return IPCResponse.error("Missing site ID");
					}
					eventConsumer.accept("reload_host".equals(command.getCommand())
							? new ReloadHostEvent(id) : new ReIndexHostEvent(id));
				}
				case "repo_checkout" -> {
					if (!(command.getHeader("repo").orElse(null) instanceof String repo) || repo.isBlank()) {
						return IPCResponse.error("Missing repository");
					}
					eventConsumer.accept(new RepoCheckoutEvent(repo));
				}
				default -> { return IPCResponse.error("Unknown command"); }
			}
			return IPCResponse.ok("Command accepted");
		} catch (IOException | RuntimeException e) {
			log.error("IPC command failed", e);
			return IPCResponse.error("Command failed. See server log.");
		}
	}
}
