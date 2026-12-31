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
export function getCSRFToken(): string | null {
    const meta = document.querySelector('meta[name="csrf-token"]');
    return meta ? meta.getAttribute('content') : null;
}

let expired = false;

export function observeActivity(touch: () => void): void {
    let lastActivity = -Infinity;
    const activity = (event: Event) => {
        if (expired || !event.isTrusted || document.visibilityState !== "visible") return;
        const now = performance.now();
        if (now - lastActivity < 30000) return;
        lastActivity = now;
        touch();
    };
    for (const type of ["keydown", "input", "pointerdown", "wheel"]) {
        document.addEventListener(type, activity, { capture: true, passive: true });
    }
}

function invalidateSession(changed: boolean): void {
    if (expired) return;
    expired = true;
    const protect = (event: BeforeUnloadEvent) => event.preventDefault();
    window.addEventListener("beforeunload", protect);
    const warn = () => {
        if (document.visibilityState !== "visible") return;
        document.removeEventListener("visibilitychange", warn);
        const reason = changed ? "Your session has changed." : "Your session has expired.";
        if (window.confirm(reason + " Copy any unsaved changes before leaving. Go to login now?")) {
            window.removeEventListener("beforeunload", protect);
            window.location.assign(window.manager.baseUrl + "/login");
        }
    };
    if (document.visibilityState === "visible") warn();
    else document.addEventListener("visibilitychange", warn);
}

export function observeSessionChanges(): () => void {
    if (!window.BroadcastChannel) return () => {};
    let channel: BroadcastChannel;
    try {
        channel = new window.BroadcastChannel("cms-session:" + window.manager.baseUrl);
    } catch {
        // Storage restrictions can disable messaging. HTTP checks still protect this tab.
        return () => {};
    }
    channel.onmessage = event => {
        if (event.data === "login" || event.data === "logout") invalidateSession(true);
    };
    return () => channel.postMessage("logout");
}

export function checkResponse(response: Response): void {
    checkSession(response.status, response.status === 403 && response.headers.get("X-CSRF-Invalid") === "true");
}

export function checkSession(status: number, invalidCsrf = false): void {
    if (status === 403 && !invalidCsrf) {
        throw new Error("Manager request forbidden. Check permissions or reload the page.");
    }
    if (status !== 401 && status !== 403) return;
    invalidateSession(invalidCsrf);
    throw new Error("Manager session unavailable");
}

export function uuid(): string {
    const cryptoApi = window.crypto;
    if (typeof cryptoApi.randomUUID === 'function') {
        return cryptoApi.randomUUID();
    }

    const bytes = cryptoApi.getRandomValues(new Uint8Array(16));
    // RFC 4122 UUID version 4 and variant bits.
    bytes[6] = (bytes[6] & 0x0f) | 0x40;
    bytes[8] = (bytes[8] & 0x3f) | 0x80;

    const hex = Array.from(bytes, byte => byte.toString(16).padStart(2, '0')).join('');
    return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-`
            + `${hex.slice(16, 20)}-${hex.slice(20)}`;
}
