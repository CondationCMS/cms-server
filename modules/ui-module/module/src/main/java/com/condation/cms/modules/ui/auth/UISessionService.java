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
import com.condation.cms.api.feature.Feature;
import com.condation.cms.api.feature.features.InjectorFeature;
import com.condation.cms.api.module.SiteModuleContext;
import com.condation.cms.auth.services.Realm;
import com.condation.cms.auth.services.User;
import com.condation.cms.auth.services.UserService;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Function;

public final class UISessionService implements Feature, AutoCloseable {
	private static final SecureRandom RANDOM = new SecureRandom();
	private final SessionStore<UISession> sessions = new InMemorySessionStore<>(1000);
	private final SessionStore<Login> logins = new InMemorySessionStore<>(10000);
	private final SessionStore<Preview> previews = new InMemorySessionStore<>(8000);
	private final String site;
	private final Duration idle;
	private final Duration lifetime;
	private final Clock clock;
	private final Function<String, Optional<User>> users;
	private final AuthorizationService authorization;
	private Instant cleanup = Instant.MIN;
	private boolean closed;

	private record Identity(User user, Set<String> permissions) {}
	private record Login(String csrf, Instant expires, Identity identity, String code, int failures) {}
	private record Failures(int count, Instant expires) {}
	private final SessionStore<Failures> failedCodes = new InMemorySessionStore<>(10000);
	private static final int MAX_PER_CODE = 3;
	private static final int MAX_PER_ACCOUNT = 5;
	private static final Duration LOGIN_TTL = Duration.ofMinutes(5);
	private record Preview(String parent, Instant expires) {}
	private record UISession(String site, Identity identity, Instant created, Instant active,
			Instant expires, String csrf, ReentrantReadWriteLock writes) {}

	public UISessionService(SiteProperties properties, SiteModuleContext context) {
		this(properties.id(), minutes(properties, "ui.session.idleMinutes", 30),
				minutes(properties, "ui.session.absoluteMinutes", 720), Clock.systemUTC(),
				name -> context.get(InjectorFeature.class).injector().getInstance(UserService.class)
						.byUsername(Realm.of("manager-users"), name),
				new AuthorizationService(context.get(RoleService.class)));
	}

	private static Duration minutes(SiteProperties properties, String key, long fallback) {
		var value = properties.get(key);
		long minutes = value == null ? fallback : Long.parseLong(value.toString());
		if (minutes <= 0) {
			throw new IllegalArgumentException(key + " must be positive");
		}
		return Duration.ofMinutes(minutes);
	}

	UISessionService(String site, Duration idle, Duration lifetime, Clock clock,
			Function<String, Optional<User>> users, AuthorizationService authorization) {
		this.site = site;
		this.idle = idle;
		this.lifetime = lifetime;
		this.clock = clock;
		this.users = users;
		this.authorization = authorization;
	}

	private static String random() {
		byte[] bytes = new byte[32];
		RANDOM.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	private Identity identity(User user) {
		return new Identity(user, authorization.getPermissionKeys(user));
	}

	private boolean current(Identity identity) {
		return users.apply(identity.user.username()).map(this::identity).filter(identity::equals).isPresent();
	}

	private boolean expired(UISession session, Instant now) {
		return !site.equals(session.site) || !now.isBefore(session.expires)
				|| !now.isBefore(session.active.plus(idle));
	}

	private Instant now() {
		Instant now = clock.instant();
		if (!now.isBefore(cleanup)) {
			sessions.removeIf(session -> expired(session, now));
			logins.removeIf(login -> !now.isBefore(login.expires));
			previews.removeIf(token -> !now.isBefore(token.expires) || sessions.get(token.parent) == null);
			failedCodes.removeIf(entry -> !now.isBefore(entry.expires));
			cleanup = now.plusSeconds(60);
		}
		return now;
	}

	public synchronized String beginLogin(String previous) {
		if (closed) throw new IllegalStateException("UI inactive");
		var now = now();
		var login = logins.get(previous);
		if (login != null && now.isBefore(login.expires)) return previous;
		String id = random();
		logins.put(id, new Login(random(), now.plus(LOGIN_TTL), null, null, 0));
		return id;
	}

	public synchronized Optional<String> loginCsrf(String id) {
		var now = now();
		return Optional.ofNullable(logins.get(id)).filter(login -> now.isBefore(login.expires)).map(Login::csrf);
	}

	private int failures(String username, Instant now) {
		var entry = failedCodes.get(username);
		return entry != null && now.isBefore(entry.expires) ? entry.count : 0;
	}

	public boolean challenge(String id, User user, String code) {
		return challenge(id, identity(user), code);
	}

	private synchronized boolean challenge(String id, Identity identity, String code) {
		var now = now();
		var login = logins.get(id);
		if (login == null || !now.isBefore(login.expires) || failures(identity.user.username(), now) >= MAX_PER_ACCOUNT) {
			return false;
		}
		logins.put(id, new Login(login.csrf, now.plus(LOGIN_TTL), identity, code, 0));
		return true;
	}

	public Optional<String> loginWithCode(String id, String csrf, String previous, String code) {
		return verifyCode(id, csrf, code).flatMap(login -> complete(id, previous, login, login.identity));
	}

	private synchronized Optional<Login> verifyCode(String id, String csrf, String code) {
		if (loginCsrf(id).filter(token -> token.equals(csrf)).isEmpty()) return Optional.empty();
		var login = logins.get(id);
		if (login.code == null) return Optional.empty();
		var username = login.identity.user.username();
		var now = clock.instant();
		int count = failures(username, now);
		if (count >= MAX_PER_ACCOUNT) return Optional.empty();
		if (!login.code.equals(code)) {
			failedCodes.put(username, new Failures(count + 1, now.plus(LOGIN_TTL)));
			if (login.failures + 1 >= MAX_PER_CODE || count + 1 >= MAX_PER_ACCOUNT) {
				logins.remove(id);
			} else {
				logins.put(id, new Login(login.csrf, login.expires, login.identity, login.code, login.failures + 1));
			}
			return Optional.empty();
		}
		return Optional.of(login);
	}

	public Optional<String> login(String id, String csrf, String previous, User user) {
		Login login;
		synchronized (this) {
			if (loginCsrf(id).filter(token -> token.equals(csrf)).isEmpty()) return Optional.empty();
			login = logins.get(id);
			if (login.identity != null) return Optional.empty();
		}
		return complete(id, previous, login, identity(user));
	}

	private Optional<String> complete(String id, String previous, Login login, Identity identity) {
		if (!current(identity)) return Optional.empty();
		synchronized (this) {
			var now = clock.instant();
			if (logins.get(id) != login || !now.isBefore(login.expires)) return Optional.empty();
			if (login.code != null) {
				String username = identity.user.username();
				if (failures(username, now) >= MAX_PER_ACCOUNT) return Optional.empty();
				failedCodes.remove(username);
			}
			logins.remove(id);
			revoke(previous);
			String key = random();
			sessions.put(key, new UISession(site, identity, now, now, now.plus(lifetime), random(), new ReentrantReadWriteLock()));
			return Optional.of(key);
		}
	}

	// Keep account and role I/O outside the site monitor. Concurrent touches preserve
	// the same lock, but a revoked session must never be restored by a late lookup.
	public Optional<Access> access(String id) {
		UISession snapshot;
		synchronized (this) {
			var instant = now();
			snapshot = sessions.get(id);
			if (snapshot == null) return Optional.empty();
			if (expired(snapshot, instant)) {
				revoke(id);
				return Optional.empty();
			}
		}
		boolean unchanged = current(snapshot.identity);
		synchronized (this) {
			var session = sessions.get(id);
			if (session == null || session.writes != snapshot.writes) return Optional.empty();
			if (!unchanged || expired(session, clock.instant())) {
				revoke(id);
				return Optional.empty();
			}
			return Optional.of(new Access(id, session));
		}
	}

	public Optional<User> user(String id) {
		return access(id).map(Access::user);
	}

	public Optional<String> csrf(String id) {
		return access(id).map(Access::csrf);
	}

	public boolean touch(String id, String csrf) {
		return access(id).map(access -> access.touch(csrf)).orElse(false);
	}

	public Optional<String> preview(String id) {
		return replacementPreview(id, null);
	}

	public Optional<String> replacementPreview(String id, String token) {
		return access(id).flatMap(access -> access.replacementPreview(token));
	}

	public Optional<String> previewUsername(String token) {
		Preview preview;
		synchronized (this) {
			preview = previews.get(token);
			if (preview == null || !clock.instant().isBefore(preview.expires)) return Optional.empty();
		}
		var user = user(preview.parent).map(User::username);
		synchronized (this) {
			return previews.get(token) == preview && clock.instant().isBefore(preview.expires)
					? user : Optional.empty();
		}
	}

	public interface Write extends AutoCloseable {
		@Override
		void close();
	}

	/** A single authenticated request. Never cache across requests. */
	public final class Access {
		private final String id;
		private final UISession session;

		private Access(String id, UISession session) {
			this.id = id;
			this.session = session;
		}

		public User user() {
			return session.identity.user;
		}

		public String csrf() {
			return session.csrf;
		}

		private boolean active(Instant instant) {
			var live = sessions.get(id);
			return live != null && live.writes == session.writes && !expired(live, instant);
		}

		public boolean touch(String csrf) {
			synchronized (UISessionService.this) {
				var instant = clock.instant();
				if (!session.csrf.equals(csrf) || !active(instant)) return false;
				sessions.put(id, new UISession(site, session.identity, session.created, instant,
						session.expires, session.csrf, session.writes));
				return true;
			}
		}

		public Optional<String> replacementPreview(String token) {
			synchronized (UISessionService.this) {
				var instant = clock.instant();
				if (!active(instant)) return Optional.empty();
				var existing = previews.get(token);
				if (existing != null && existing.parent.equals(id)
						&& (instant.plusSeconds(300).isBefore(existing.expires)
							|| existing.expires.equals(session.expires))) {
					return Optional.empty();
				}
				String replacement = random();
				var expires = instant.plusSeconds(3600);
				previews.put(replacement, new Preview(id, expires.isBefore(session.expires) ? expires : session.expires));
				return Optional.of(replacement);
			}
		}

		/** Recheck after reading the body. Close on the same thread, before sending the response. */
		public Optional<Write> beginWrite() {
			if (access(id).isEmpty()) return Optional.empty();
			var lock = session.writes.readLock();
			synchronized (UISessionService.this) {
				// Admission and revocation are mutually exclusive. Never wait under the site monitor.
				if (!active(clock.instant()) || !lock.tryLock()) return Optional.empty();
				return Optional.of(lock::unlock);
			}
		}

		public void logout(String login) {
			UISessionService.this.logout(id, login, session);
		}
	}

	public void logout(String id, String login) {
		logout(id, login, null);
	}

	private void logout(String id, String login, UISession authenticated) {
		UISession session;
		synchronized (this) {
			// Concurrent logout requests must both drain the same admitted writes.
			session = authenticated != null ? authenticated : sessions.get(id);
			logins.remove(login);
			revoke(id);
		}
		if (session != null) {
			// Wait outside the site monitor so other sessions and self-revoking RPCs can proceed.
			var barrier = session.writes.writeLock();
			barrier.lock();
			barrier.unlock();
		}
	}

	public synchronized void revoke(String id) {
		sessions.remove(id);
		previews.removeIf(token -> token.parent.equals(id));
	}

	public synchronized void revokeUser(String username) {
		sessions.removeIf(session -> session.identity.user.username().equals(username));
		logins.removeIf(login -> login.identity != null && login.identity.user.username().equals(username));
		previews.removeIf(token -> sessions.get(token.parent) == null);
	}

	public synchronized void revokeAll() {
		sessions.clear();
		logins.clear();
		previews.clear();
		failedCodes.clear();
	}

	@Override
	public synchronized void close() {
		closed = true;
		revokeAll();
	}
}
