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
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;

public class IPCServer extends Thread implements AutoCloseable {

	private final ServerSocket socket;
	private final IPCProtocol protocol;

	public IPCServer(IPCProperties properties, IPCProtocol protocol) throws IOException {
		// Bind before publishing the PID, so a failed bind cannot leave an unreachable CLI.
		socket = new ServerSocket(properties.port(), 50, InetAddress.getLoopbackAddress());
		this.protocol = protocol;
	}

	int port() {
		return socket.getLocalPort();
	}

	@Override
	public void run() {
		try {
			while (!socket.isClosed()) {
				new IPCServerThread(socket.accept(), protocol).start();
			}
		} catch (IOException e) {
			if (!socket.isClosed()) {
				throw new RuntimeException(e);
			}
		}
	}

	@Override
	public void close() throws IOException {
		socket.close();
	}
}
