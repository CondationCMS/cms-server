package com.condation.cms.test.e2e;

/*-
 * #%L
 * cms-test-server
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

import com.condation.cms.cli.CMSCli;
import com.condation.cms.cli.tools.CLIServerUtils;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 *
 * @author thmar
 */
public class CMSServerExtension implements BeforeAllCallback, AutoCloseable {

    private static final String DEFAULT_SERVER_HOME = "../test-server";
    private static final long DEFAULT_STARTUP_TIMEOUT_SECONDS = 120;

    private final String serverHome;

    public CMSServerExtension() {
        this(System.getProperty("cms.test.home", DEFAULT_SERVER_HOME));
    }

    public CMSServerExtension(String serverHome) {
        this.serverHome = serverHome;
    }

    @Override
    public void beforeAll(ExtensionContext context) throws Exception {
        var store = context.getRoot().getStore(ExtensionContext.Namespace.GLOBAL);
        var server = store.computeIfAbsent("server:" + serverHome,
                _ -> new TestServer(serverHome), TestServer.class);
        server.awaitStartup();
    }

    @Override
    public void close() {
        // Intentionally empty — shutdown is handled via the GLOBAL store above
    }

    private static final class TestServer implements AutoCloseable {
        private final String serverHome;
        private final CompletableFuture<Void> startup = new CompletableFuture<>();
        private final Thread serverThread;

        private TestServer(String serverHome) {
            this.serverHome = serverHome;
            System.setProperty("cms.home", serverHome);
            serverThread = Thread.ofPlatform().daemon().name("cms-test-server").start(this::start);
        }

        private void start() {
            try {
                var cli = CMSCli.getCommandLine();
                cli.setExecutionExceptionHandler((exception, commandLine, _) -> {
                    startup.completeExceptionally(exception);
                    return commandLine.getCommandSpec().exitCodeOnExecutionException();
                });
                var exitCode = cli.execute("server", "start");
                if (exitCode != 0) {
                    throw new IllegalStateException("Server start exited with code " + exitCode);
                }
                if (!ownsPidFile()) {
                    throw new IllegalStateException("Server start did not write the PID of the test process");
                }
                startup.complete(null);
            } catch (Exception | LinkageError failure) {
                startup.completeExceptionally(failure);
            }
        }

        private void awaitStartup() throws InterruptedException {
            long timeoutSeconds = Long.getLong("cms.test.startupTimeoutSeconds", DEFAULT_STARTUP_TIMEOUT_SECONDS);
            try {
                startup.get(timeoutSeconds, TimeUnit.SECONDS);
            } catch (ExecutionException failure) {
                throw new IllegalStateException("Could not start the CMS test server", failure.getCause());
            } catch (TimeoutException failure) {
                var timeout = new IllegalStateException(
                        "CMS test server did not start within " + timeoutSeconds + " seconds", failure);
                startup.completeExceptionally(timeout);
                throw timeout;
            }
        }

        private boolean ownsPidFile() throws IOException {
            return CLIServerUtils.getCMSProcess()
                    .filter(process -> process.pid() == ProcessHandle.current().pid())
                    .isPresent();
        }

        @Override
        public void close() throws Exception {
            if (startup.isCompletedExceptionally()) {
                serverThread.interrupt();
            }
            serverThread.join(10_000);
            System.setProperty("cms.home", serverHome);
            if (ownsPidFile()) {
                CMSCli.main("server", "stop");
            }
        }
    }
}
