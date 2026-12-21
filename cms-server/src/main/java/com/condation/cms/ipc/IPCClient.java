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
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class IPCClient {

	private final IPCProperties properties;

	public void send(Command command) throws IOException {
		exchange(command, false);
	}

	public IPCResponse request(Command command) throws IOException {
		return exchange(command, true);
	}

	private IPCResponse exchange(Command command, boolean awaitReply) throws IOException {
		try (var socket = new Socket(InetAddress.getLoopbackAddress(), properties.port());
				var out = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8)) {
			properties.password().ifPresent(password -> command.setHeader("ipc.auth", password));
			out.println(new IPCCommands().toJsonString(command));
			if (out.checkError()) {
				throw new IOException("Failed to send IPC command");
			}
			if (!awaitReply) {
				return IPCResponse.ok("Sent");
			}
			socket.setSoTimeout(120000);
			var in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
			var response = IPCCommands.GSON.fromJson(in.readLine(), IPCResponse.class);
			if (response == null) {
				throw new IOException("Missing IPC response");
			}
			return response;
		}
	}
}
