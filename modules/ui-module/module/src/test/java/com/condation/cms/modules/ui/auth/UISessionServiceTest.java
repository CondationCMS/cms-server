package com.condation.cms.modules.ui.auth;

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

import com.condation.cms.api.SiteProperties;
import com.condation.cms.api.feature.features.SitePropertiesFeature;
import com.condation.cms.api.module.SiteModuleContext;
import com.condation.cms.modules.ui.extensionpoints.UIModuleLifecycle;
import com.condation.cms.auth.services.User;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class UISessionServiceTest {
	private final Clock clock = mock(Clock.class);
	private final HashMap<String, User> users = new HashMap<>();
	private final UISessionService sessions = service("one");

	private UISessionService service(String site) {
		when(clock.instant()).thenReturn(Instant.EPOCH);
		return new UISessionService(site, Duration.ofMinutes(30), Duration.ofHours(12), clock,
				name -> Optional.ofNullable(users.get(name)), new AuthorizationService());
	}

	private void at(int minutes) {
		when(clock.instant()).thenReturn(Instant.EPOCH.plusSeconds(60L * minutes));
	}

	private User user(String name) {
		return users.computeIfAbsent(name, key -> new User(key, "hash", new String[]{"admin"}));
	}

	private String login(String name) {
		String id = sessions.beginLogin(null);
		return sessions.login(id, sessions.loginCsrf(id).orElseThrow(), null, user(name)).orElseThrow();
	}

	@Test
	void rotatesLoginAndRejectsCrossUse() {
		String old = login("editor");
		String id = sessions.beginLogin("planted");
		assertThat(id).isNotEqualTo("planted").isEqualTo(sessions.beginLogin(id));
		assertThat(sessions.user(id)).isEmpty();
		assertThat(sessions.preview(id)).isEmpty();
		var csrf = sessions.loginCsrf(id).orElseThrow();
		assertThat(sessions.login(id, "wrong", old, user("editor"))).isEmpty();
		var key = sessions.login(id, csrf, old, user("editor")).orElseThrow();
		assertThat(key).matches("[a-zA-Z0-9_-]{43}").isNotIn(id, old, csrf);
		assertThat(sessions.user(old)).isEmpty();
		assertThat(sessions.loginCsrf(id)).isEmpty();
		String token = sessions.preview(key).orElseThrow();
		String other = sessions.preview(key).orElseThrow();
		assertThat(sessions.previewUsername(token)).contains("editor");
		assertThat(sessions.previewUsername(other)).contains("editor");
		assertThat(sessions.user(token)).isEmpty();
		assertThat(sessions.previewUsername(key)).isEmpty();
		assertThat(sessions.previewUsername(sessions.csrf(key).orElseThrow())).isEmpty();
		assertThat(sessions.touch(key, token)).isFalse();
		assertThat(sessions.touch(key, csrf)).isFalse();
		assertThat(sessions.touch(key, sessions.csrf(login("second")).orElseThrow())).isFalse();
	}

	@Test
	void readsDoNotTouchAndExpiredCookiesCannotRestoreSessions() {
		var key = login("editor");
		var csrf = sessions.csrf(key).orElseThrow();
		var token = sessions.preview(key).orElseThrow();
		at(29);
		assertThat(sessions.previewUsername(token)).isPresent();
		assertThat(sessions.user(key)).isPresent();
		at(30);
		assertThat(sessions.touch(key, csrf)).isFalse();
		assertThat(sessions.previewUsername(token)).isEmpty();
		assertThat(sessions.user(key)).isEmpty();
	}

	@Test
	void activityNeverMovesAbsoluteOrPreviewDeadline() {
		var key = login("editor");
		var csrf = sessions.csrf(key).orElseThrow();
		var preview = sessions.preview(key).orElseThrow();
		for (int minute = 20; minute < 720; minute += 20) {
			at(minute);
			assertThat(sessions.touch(key, csrf)).isTrue();
			assertThat(sessions.previewUsername(preview).isPresent()).isEqualTo(minute < 60);
		}
		var last = sessions.preview(key).orElseThrow();
		at(720);
		assertThat(sessions.touch(key, csrf)).isFalse();
		assertThat(sessions.previewUsername(last)).isEmpty();
	}

	@Test
	void userAndSiteRevocationAndReload() {
		var key = login("a");
		var second = login("a");
		var other = login("b");
		var preview = sessions.preview(key).orElseThrow();
		var site = service("two");
		assertThat(site.user(key)).isEmpty();
		assertThat(site.previewUsername(preview)).isEmpty();
		sessions.revokeUser("a");
		assertThat(sessions.user(key)).isEmpty();
		assertThat(sessions.user(second)).isEmpty();
		assertThat(sessions.previewUsername(preview)).isEmpty();
		assertThat(sessions.user(other)).isPresent();
		var token = sessions.preview(other).orElseThrow();
		sessions.close();
		assertThat(sessions.user(other)).isEmpty();
		assertThat(sessions.previewUsername(token)).isEmpty();
		assertThat(service("one").user(other)).isEmpty();
	}

	@Test
	void accountChangesInvalidatePreviewAndManager() {
		var key = login("a");
		var token = sessions.preview(key).orElseThrow();
		users.put("a", new User("a", "new", new String[]{"admin"}));
		assertThat(sessions.previewUsername(token)).isEmpty();
		assertThat(sessions.user(key)).isEmpty();
		key = login("a");
		users.remove("a");
		assertThat(sessions.user(key)).isEmpty();
	}

	@Test
	void secondFactorIsBoundToLoginAndExpiresFromIssue() {
		var id = sessions.beginLogin(null);
		var csrf = sessions.loginCsrf(id).orElseThrow();
		at(4);
		assertThat(sessions.challenge(id, user("a"), "123456")).isTrue();
		at(5);
		assertThat(sessions.loginWithCode(id, "wrong", null, "123456")).isEmpty();
		assertThat(sessions.login(id, csrf, null, user("a"))).isEmpty();
		assertThat(sessions.loginCsrf(id)).contains(csrf);
		at(9);
		assertThat(sessions.loginWithCode(id, csrf, null, "123456")).isEmpty();
		assertThat(sessions.loginCsrf(id)).isEmpty();
	}

	@Test
	void onlyOneConcurrentVerificationSucceeds() throws Exception {
		var id = sessions.beginLogin(null);
		var csrf = sessions.loginCsrf(id).orElseThrow();
		sessions.challenge(id, user("a"), "123456");
		sessions.challenge(id, user("a"), "654321");
		assertThat(sessions.loginWithCode(id, csrf, null, "123456")).isEmpty();
		try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
			var first = pool.submit(() -> sessions.loginWithCode(id, csrf, null, "654321"));
			var second = pool.submit(() -> sessions.loginWithCode(id, csrf, null, "654321"));
			assertThat(first.get().isPresent()).isNotEqualTo(second.get().isPresent());
		}
		assertThat(sessions.loginWithCode(id, csrf, null, "654321")).isEmpty();
	}

	@Test
	void wrongCodesAreLimitedAcrossChallengesAndResetAfterCooldown() {
		for (int attempts : new int[]{3, 2}) {
			var id = sessions.beginLogin(null);
			var csrf = sessions.loginCsrf(id).orElseThrow();
			assertThat(sessions.challenge(id, user("a"), "123456")).isTrue();
			for (int i = 0; i < attempts; i++) {
				assertThat(sessions.loginWithCode(id, csrf, null, "wrong")).isEmpty();
			}
			assertThat(sessions.loginWithCode(id, csrf, null, "123456")).isEmpty();
		}
		assertThat(sessions.challenge(sessions.beginLogin(null), user("a"), "123456")).isFalse();
		assertThat(sessions.challenge(sessions.beginLogin(null), user("b"), "123456")).isTrue();
		at(5);
		assertThat(sessions.challenge(sessions.beginLogin(null), user("a"), "123456")).isTrue();
	}

	@Test
	void sessionCapacityEvictsOldestAndInvalidatesItsPreview() {
		var oldest = login("editor");
		var preview = sessions.preview(oldest).orElseThrow();
		var next = login("editor");
		for (int i = 0; i < 999; i++) login("editor");
		assertThat(sessions.user(oldest)).isEmpty();
		assertThat(sessions.previewUsername(preview)).isEmpty();
		assertThat(sessions.user(next)).isPresent();
	}

	@Test
	void lifecycleInstallsAndRemovesSiteStore() {
		var context = new SiteModuleContext();
		var site = mock(SiteProperties.class);
		when(site.id()).thenReturn("one");
		when(site.get("ui.session.idleMinutes")).thenReturn(15L);
		context.add(SitePropertiesFeature.class, new SitePropertiesFeature(site));
		var module = new UIModuleLifecycle();
		module.setContext(context);
		assertThat(context.has(UISessionService.class)).isFalse();
		module.activate();
		var original = context.get(UISessionService.class);
		var login = original.beginLogin(null);
		module.deactivate();
		assertThat(original.loginCsrf(login)).isEmpty();
		assertThat(context.has(UISessionService.class)).isFalse();
		module.activate();
		assertThat(context.get(UISessionService.class)).isNotSameAs(original);
		module.deactivate();
	}

	@Test
	void boundedStorageAndCleanup() {
		var first = sessions.beginLogin(null);
		for (int i = 0; i < 10000; i++) sessions.beginLogin(null);
		assertThat(sessions.loginCsrf(first)).isEmpty();
		var key = login("a");
		var token = sessions.preview(key).orElseThrow();
		for (int i = 0; i < 8000; i++) sessions.preview(key);
		assertThat(sessions.previewUsername(token)).isEmpty();
		assertThat(sessions.user(key)).isPresent();
	}

	@Test
	void logoutDuringPendingWrite() throws Exception {
		var key = login("editor");
		var other = login("other");
		var pending = sessions.access(key).orElseThrow();
		var logout = sessions.access(key).orElseThrow();
		var token = sessions.preview(key).orElseThrow();
		try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
			Future<?> finished;
			try (var permit = pending.beginWrite().orElseThrow()) {
				finished = pool.submit(() -> logout.logout(null));
				// Revocation is visible before logout acknowledges the in-flight write.
				var deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
				while (pending.touch(pending.csrf()) && System.nanoTime() < deadline) Thread.yield();
				assertThat(sessions.user(key)).isEmpty();
				assertThat(sessions.previewUsername(token)).isEmpty();
				assertThat(pending.beginWrite()).isEmpty();
				assertThat(finished.isDone()).isFalse();
				assertThat(sessions.user(other)).isPresent();
			}
			finished.get(5, TimeUnit.SECONDS);
			assertThat(pending.beginWrite()).isEmpty();
		}
	}

	@Test
	void logoutDuringPreviewRenewal() throws Exception {
		try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
			for (int i = 0; i < 50; i++) {
				var key = login("editor");
				var activity = sessions.access(key).orElseThrow();
				var preview = sessions.preview(key).orElseThrow();
				var renewal = pool.submit(() -> activity.replacementPreview(null));
				sessions.logout(key, null);
				renewal.get().ifPresent(token -> assertThat(sessions.previewUsername(token)).isEmpty());
				assertThat(sessions.previewUsername(preview)).isEmpty();
				assertThat(activity.replacementPreview(preview)).isEmpty();
			}
		}
	}

	@Test
	void simultaneousSessionsOnRootAndContextSite() {
		var root = login("editor");
		var de = service("de");
		var id = de.beginLogin(null);
		var key = de.login(id, de.loginCsrf(id).orElseThrow(), null, user("editor")).orElseThrow();
		var token = de.preview(key).orElseThrow();
		assertThat(sessions.previewUsername(token)).isEmpty();
		assertThat(de.access(root)).isEmpty();
		assertThat(de.touch(key, sessions.csrf(root).orElseThrow())).isFalse();
		sessions.access(root).orElseThrow().logout(null);
		assertThat(de.previewUsername(token)).contains("editor");
		assertThat(de.user(key)).isPresent();
	}

	@Test
	void activityChecksAccountOnceAndWritesRecheckAfterBody() {
		var reads = new AtomicInteger();
		var site = new UISessionService("site", Duration.ofMinutes(30), Duration.ofHours(12), clock,
				name -> {
					reads.incrementAndGet();
					return Optional.ofNullable(users.get(name));
				}, new AuthorizationService());
		var id = site.beginLogin(null);
		var key = site.login(id, site.loginCsrf(id).orElseThrow(), null, user("a")).orElseThrow();
		reads.set(0);
		var request = site.access(key).orElseThrow();
		assertThat(request.touch(request.csrf())).isTrue();
		assertThat(request.replacementPreview(null)).isPresent();
		assertThat(reads.get()).isOne();
		users.remove("a");
		assertThat(request.beginWrite()).isEmpty();
		assertThat(reads.get()).isEqualTo(2);
	}

	@Test
	void blockedLookupDoesNotHoldSiteMonitorOrRestoreLogout() throws Exception {
		var started = new CountDownLatch(1);
		var resume = new CountDownLatch(1);
		var block = new AtomicBoolean();
		var site = new UISessionService("site", Duration.ofMinutes(30), Duration.ofHours(12), clock,
				name -> {
					if (block.get()) {
						started.countDown();
						try {
							if (!resume.await(10, TimeUnit.SECONDS)) throw new AssertionError("lookup timed out");
						} catch (InterruptedException ex) {
							throw new AssertionError(ex);
						}
					}
					return Optional.ofNullable(users.get(name));
				}, new AuthorizationService());
		var id = site.beginLogin(null);
		var key = site.login(id, site.loginCsrf(id).orElseThrow(), null, user("a")).orElseThrow();
		var logout = site.access(key).orElseThrow();
		block.set(true);
		try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
			var pending = pool.submit(() -> site.access(key));
			try {
				assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
				pool.submit(() -> logout.logout(null)).get(5, TimeUnit.SECONDS);
			} finally {
				resume.countDown();
			}
			assertThat(pending.get()).isEmpty();
		}
	}

	@Test
	void logoutCannotBeUndoneByConcurrentTouch() throws Exception {
		try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
			for (int i = 0; i < 50; i++) {
				var key = login("a");
				var csrf = sessions.csrf(key).orElseThrow();
				var touch = pool.submit(() -> sessions.touch(key, csrf));
				sessions.revoke(key);
				touch.get();
				assertThat(sessions.user(key)).isEmpty();
			}
		}
	}
}
