# Manager

Open `http://localhost:2020/manager/` on the demo site. For a site mounted under a context path, include that path before `/manager/`.

The HTTP examples use the cms-manager-session cookie and the CSRF token from the signed-in manager. Set `managerCookie` to the Cookie header value and `csrfToken` to the token before running a request.

## Upgrading the Manager

Sign in again after upgrading. The UI ignores the previous `ui.secret` setting and no longer requires `CMS_UI_SECRET`. Remove obsolete settings from deployment templates when convenient. Old access, refresh and preview credentials cannot establish a session. Successful sign-in and logout clear the old access and refresh cookies. Replace the entire UI module directory during deployment to avoid stale libraries.

Enable the UI only on editing sites. Each active site has its own in-memory store. Restarting or unloading the module ends all sessions and previews on that site. Route all requests for that site, including preview, to the same instance. Separate preview servers can no longer share a signing secret. Delivery sites without the UI have no Manager sessions.

Use HTTPS in production, including the browser-facing side of any reverse proxy. Preserve the site's configured context path. Only explicit development mode permits HTTP. The host-only, HttpOnly, SameSite=Strict session cookie has no persistent expiry and is scoped to the site's Manager path (for example `/de/manager`). Use distinct hosts or context paths for different editing sites. Cookies do not distinguish ports.

Optional site settings in TOML use positive whole minutes.

```toml
[ui.session]
idleMinutes = 30
absoluteMinutes = 720
```

The first limit measures inactivity. The second runs from sign-in, even while typing. The visible editor sends a throttled POST to `/manager/activity` on user input. Reading assets, polling and previewing do not extend a session. Copy unsaved work before signing in again. Expired API calls return 401. The Manager returns 403 with `X-CSRF-Invalid: true` when the session cookie and CSRF token no longer match. Writes are never replayed automatically.

Signing in or out in another tab warns open editors on the same origin and Manager path. A background tab shows the warning when you return to it. If browser messaging is unavailable, the next authenticated write or activity request detects the change. Copy unsaved edits before leaving the page.

Logout immediately revokes the session and its preview tokens. RPCs, hooks and uploads recheck the session after reading the request body. Logout waits for operations already admitted to finish before responding. It does not wait for a pending request body or for other sessions.

Login and two-factor verification use the login page's CSRF value and a five-minute anonymous cookie. After login send the Manager page's `csrf-token` meta value in `X-CSRF-Token` on every write, including POST logout. The refresh route and CSRF generation RPC are gone. Never put session cookies or CSRF values in URLs. The service rechecks the manager-users account and effective permissions on access. There is no separate account suspension event in UserService. External account file changes are detected on the next access.

Each new two-factor code expires five minutes after issuance and replaces the previous code for that login. Three incorrect codes invalidate the login. Five failures for the same account on a site, each less than five minutes apart, block verification and new challenges for five minutes after the last failure. Successful verification clears the counter.

Preview requires a separate HttpOnly cookie valid for at most one hour and only while its parent session remains valid. The server ignores the legacy preview-token query parameter. Remove it from saved links. Sites under different context paths use distinct preview cookie names and paths. Deploy the server and UI module together.
