package com.condation.cms.modules.ui.http;

/*-
 * #%L
 * UI Module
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIOException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import org.eclipse.jetty.server.Handler;
import org.eclipse.jetty.server.LocalConnector;
import org.eclipse.jetty.server.Request;
import org.eclipse.jetty.server.Response;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.util.Callback;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UploadHandlerSecurityTest {

	@TempDir
	Path temporaryDirectory;

	@Test
	void createsAPrivateUploadWorkDirectoryOutsideThePublicOutputDirectory() throws Exception {
		Path outputDirectory = temporaryDirectory.resolve("assets");

		var handler = new UploadHandler("/upload", outputDirectory, false);

		Path workDirectory = temporaryDirectory.resolve(".condation-upload-work");
		assertThat(outputDirectory).doesNotExist();
		assertThat(workDirectory).doesNotExist();
		assertThat(sendEmptyUpload(handler)).startsWith("HTTP/1.1 400");
		assertThat(workDirectory).isDirectory();
		assertThat(workDirectory.toRealPath()).hasParentRaw(temporaryDirectory.toRealPath());
		assertThat(workDirectory.startsWith(outputDirectory)).isFalse();
		if (Files.getFileStore(workDirectory).supportsFileAttributeView("posix")) {
			assertThat(Files.getPosixFilePermissions(workDirectory))
					.isEqualTo(PosixFilePermissions.fromString("rwx------"));
		}
	}

	@Test
	void rejectsTheUploadWhenPrivateStorageCannotBePrepared() throws Exception {
		Path workDirectory = Files.createFile(temporaryDirectory.resolve(".condation-upload-work"));
		Path outputDirectory = temporaryDirectory.resolve("assets");

		var handler = new UploadHandler("/upload", outputDirectory, false);

		assertThat(outputDirectory).doesNotExist();
		assertThat(sendEmptyUpload(handler)).startsWith("HTTP/1.1 500");
		assertThat(workDirectory).isRegularFile();
		assertThat(outputDirectory).isEmptyDirectory();
	}

	@Test
	void stripsClientSidePathsFromUploadedFilenames() throws Exception {
		UploadHandler handler = new UploadHandler("/upload", temporaryDirectory.resolve("assets"), false);

		assertThat(handler.slugifyFilename("../../Bad Name.PNG")).isEqualTo("bad-name.png");
		assertThat(handler.slugifyFilename("..\\..\\Photo.JPEG")).isEqualTo("photo.jpeg");
		assertThatIOException()
				.isThrownBy(() -> handler.slugifyFilename("image.invalid-extension"));
	}

	private String sendEmptyUpload(UploadHandler handler) throws Exception {
		var server = new Server();
		var connector = new LocalConnector(server);
		server.addConnector(connector);
		server.setHandler(new Handler.Abstract() {
			@Override
			public boolean handle(Request request, Response response, Callback callback) throws Exception {
				return handler.handle(request, response, callback);
			}
		});
		server.start();
		try {
			var body = "--example--\r\n";
			return connector.getResponse(
					"POST /upload HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n"
					+ "Content-Type: multipart/form-data; boundary=example\r\nContent-Length: "
					+ body.length() + "\r\n\r\n" + body);
		} finally {
			server.stop();
		}
	}
}
