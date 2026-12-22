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



import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class IPCServerThread extends Thread {

	private final Socket socket;
	private final IPCProtocol protocol;

	public IPCServerThread(Socket socket, IPCProtocol protocol) {
		super("IPCServerThread");
		this.socket = socket;
		this.protocol = protocol;
	}

	@Override
	public void run() {
		try (socket;
				var out = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8);
				var in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {
			socket.setSoTimeout(10000);
			String line = in.readLine();
			if (line != null) {
				out.println(IPCCommands.GSON.toJson(protocol.processInput(line)));
			}
		} catch (IOException e) {
			log.error("IPC connection failed", e);
		}
	}
}
