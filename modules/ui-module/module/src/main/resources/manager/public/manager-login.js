"use strict";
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
const ui = {
    state: "login"
};
const setWarningMessage = (message) => {
    const alert = document.querySelector("#loginMessage");
    if (alert) {
        alert.innerHTML = message;
        alert.classList.add("alert-warning");
    }
};
const clearMessage = () => {
    const alert = document.querySelector("#loginMessage");
    if (alert) {
        alert.innerHTML = "";
        alert.classList.remove("alert-warning");
    }
};
const loginResponse = async (response) => {
    if (!response.ok) {
        setWarningMessage("Login expired or blocked. Reload the page and try again later.");
        return { status: "blocked" };
    }
    const result = await response.json();
    if (result.status === "ok" && window.BroadcastChannel) {
        try {
            const channel = new window.BroadcastChannel("cms-session:" + window.ui.baseUrl);
            channel.postMessage("login");
            channel.close();
        }
        catch {
            // Other tabs still detect stale credentials on their next request.
        }
    }
    return result;
};
const signIn = (e) => {
    e.preventDefault();
    clearMessage();
    fetch(window.ui.login_url, {
        method: "POST",
        headers: {
            "X-CSRF-Token": window.ui.csrf,
            "Content-Type": "application/json"
        },
        body: JSON.stringify({
            command: "login",
            data: {
                username: document.querySelector("#inputUsername")?.value,
                password: document.querySelector("#inputPassword")?.value
            }
        })
    })
        .then(loginResponse)
        .then(result => {
        if (result.status === "blocked")
            return;
        if (result.status === "2fa_required") {
            document.querySelector("#signIn")?.classList.toggle("hidden");
            document.querySelector("#validate")?.classList.toggle("hidden");
            ui.state = "validate";
        }
        else if (result.status === "ok") {
            window.location.href = result.redirect || window.ui.manager_url;
        }
        else {
            setWarningMessage("Login failed, maybe your credentials are incorrect. Please try again or contact your admin.");
        }
    });
};
const validate = (e) => {
    e.preventDefault();
    clearMessage();
    // 2FA-Feld anzeigen oder ist schon sichtbar
    const code = document.querySelector("#inputCode")?.value;
    fetch(window.ui.login_url, {
        method: "POST",
        headers: {
            "X-CSRF-Token": window.ui.csrf,
            "Content-Type": "application/json"
        },
        body: JSON.stringify({
            command: "validate",
            data: {
                code: code
            }
        })
    })
        .then(loginResponse)
        .then(validateResult => {
        if (validateResult.status === "blocked")
            return;
        if (validateResult.status === "ok") {
            window.location.href = validateResult.redirect || window.ui.manager_url;
        }
        else {
            setWarningMessage("Validation of the login code failed. Please try again or contact your admin.");
        }
    });
};
const formSubmit = (e) => {
    e.preventDefault();
    if (ui.state === "login") {
        signIn(e);
    }
    else {
        validate(e);
    }
};
if (document.querySelector("#resetButton")) {
    document.querySelector("#resetButton")?.addEventListener("click", (e) => {
        ui.state = "login";
        document.querySelector("#loginForm").reset();
        document.querySelector("#signIn")?.classList.remove("hidden");
        document.querySelector("#validate")?.classList.add("hidden");
    });
}
if (document.querySelector("#validateButton")) {
    document.querySelector("#validateButton")?.addEventListener("click", validate);
}
document.querySelector("#signInButton")?.addEventListener("click", signIn);
document.querySelector("#loginForm")?.addEventListener("submit", formSubmit);
