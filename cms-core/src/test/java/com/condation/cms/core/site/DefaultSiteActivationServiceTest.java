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

import com.condation.cms.api.eventbus.Event;
import com.condation.cms.api.eventbus.events.lifecycle.HostDisabledEvent;
import com.condation.cms.api.eventbus.events.lifecycle.HostEnabledEvent;
import com.condation.cms.core.eventbus.DefaultEventBus;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DefaultSiteActivationServiceTest {

	@TempDir Path home;
	private final DefaultEventBus events = new DefaultEventBus();

	private DefaultSiteActivationService service() throws IOException {
		return new DefaultSiteActivationService(home.resolve("config/disabled-sites.yaml"), events);
	}

	@Test
	void persistsOnlyChangesAndNotifiesOncePerTransition() throws Exception {
		var changes = new ArrayList<Event>();
		events.register(HostDisabledEvent.class, changes::add);
		events.register(HostEnabledEvent.class, changes::add);
		var sites = service();
		assertThat(sites.isEnabled("demo")).isTrue();
		sites.disable("demo");
		sites.disable("demo");
		sites.disable("yes");
		sites = service();
		assertThat(sites.disabledSites()).containsExactlyInAnyOrder("demo", "yes");
		sites.enable("demo");
		sites.enable("demo");
		assertThat(service().disabledSites()).containsExactly("yes");
		assertThat(changes).containsExactly(new HostDisabledEvent("demo"), new HostDisabledEvent("yes"),
				new HostEnabledEvent("demo"));
	}

	@Test
	void refusesInvalidStateAndDoesNotApplyFailedWrites() throws Exception {
		var sites = service();
		Files.createDirectories(home.resolve("config/disabled-sites.yaml"));
		assertThatThrownBy(() -> sites.disable("demo")).isInstanceOf(IOException.class);
		assertThat(sites.isEnabled("demo")).isTrue();
		Files.delete(home.resolve("config/disabled-sites.yaml"));
		Files.writeString(home.resolve("config/disabled-sites.yaml"), "disabled: wrong");
		assertThatThrownBy(this::service).isInstanceOf(IOException.class);
	}

	@Test
	void treatsEmptyFileAndEmptyListAsNoDisabledSites() throws Exception {
		var file = home.resolve("config/disabled-sites.yaml");
		Files.createDirectories(file.getParent());
		for (var content : new String[]{"", "disabled:", "disabled: []", "other: 1"}) {
			Files.writeString(file, content);
			assertThat(service().disabledSites()).as(content).isEmpty();
		}
	}

	@Test
	void keepsPersistedStateWhenListenerFails() throws Exception {
		events.register(HostDisabledEvent.class, _ -> { throw new IllegalStateException("listener"); });
		var sites = service();
		sites.disable("demo");
		assertThat(sites.isEnabled("demo")).isFalse();
		assertThat(service().disabledSites()).containsExactly("demo");
	}

	@Test
	void waitsForRunningCheckoutAndLeavesOtherSitesIndependent() throws Exception {
		var sites = service();
		var running = new CountDownLatch(1);
		var finish = new CountDownLatch(1);
		try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
			var checkout = executor.submit(() -> sites.runIfEnabled("demo", () -> {
				running.countDown();
				try {
					finish.await();
				} catch (InterruptedException ex) {
					throw new AssertionError(ex);
				}
			}));
			try {
				assertThat(running.await(5, TimeUnit.SECONDS)).isTrue();
				var disable = executor.submit(() -> { sites.disable("demo"); return true; });
				assertThatThrownBy(() -> disable.get(100, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
				executor.submit(() -> { sites.disable("other"); return true; }).get(5, TimeUnit.SECONDS);
				finish.countDown();
				assertThat(checkout.get()).isTrue();
				disable.get(5, TimeUnit.SECONDS);
			} finally {
				finish.countDown();
			}
			assertThat(sites.runIfEnabled("demo", () -> { throw new AssertionError(); })).isFalse();
			sites.enable("demo");
			assertThat(sites.runIfEnabled("demo", () -> {})).isTrue();
			assertThat(service().disabledSites()).containsExactly("other");
		}
	}
}
