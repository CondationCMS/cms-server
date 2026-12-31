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
import frameMessenger from '@cms/modules/frameMessenger.js';
import { activatePreviewOverlay, getPreviewFrame, loadPreview } from '@cms/modules/preview.utils.js';
import { UIStateManager } from '@cms/modules/ui-state.js';
import { updateStateButton } from '@cms/modules/manager-ui.js';
import { EventBus } from '@cms/modules/event-bus.js';
import { initMessageHandlers } from '@cms/modules/manager/manager.message.handlers.js';
import { getCSRFToken, checkResponse, observeActivity, observeSessionChanges } from '@cms/modules/utils.js';
frameMessenger.on('load', (payload) => {
    EventBus.emit("preview:loaded", {});
});
let signingOut = false;
const sessionPost = async (path) => {
    const response = await fetch(window.manager.baseUrl + path, {
        method: "POST",
        headers: { "X-CSRF-Token": getCSRFToken() }
    });
    if (signingOut && path === "/activity")
        return;
    checkResponse(response);
    if (!response.ok)
        throw new Error("Manager request failed");
};
document.addEventListener("DOMContentLoaded", function () {
    const notifyLogout = observeSessionChanges();
    observeActivity(() => sessionPost("/activity").catch(error => console.warn("Manager activity failed", error)));
    document.getElementById("cms-action-logout")?.addEventListener("click", async () => {
        if (signingOut)
            return;
        signingOut = true;
        try {
            await sessionPost("/logout");
            notifyLogout();
            window.location.assign(window.manager.baseUrl + "/login");
        }
        catch (error) {
            signingOut = false;
            console.warn("Manager logout failed", error);
        }
    });
    activatePreviewOverlay();
    const iframe = getPreviewFrame();
    iframe.addEventListener("load", previewLoadedHandler);
    const urlParams = new URLSearchParams(window.location.search);
    const pageUrl = urlParams.get('page');
    /*
        The page parameter is used for deep links when switching sites.
    */
    if (pageUrl) {
        loadPreview(pageUrl);
        // Clean the URL
        const newUrl = window.location.pathname;
        window.history.replaceState({}, document.title, newUrl);
    }
    else {
        const preview = UIStateManager.getTabState("preview", null);
        if (preview && preview.siteId === window.manager.siteId) {
            loadPreview(preview.url);
        }
        else {
            loadPreview(window.manager.previewUrl);
        }
    }
    initMessageHandlers();
});
const previewLoadedHandler = () => {
    try {
        const iframe = getPreviewFrame();
        const currentUrl = iframe.contentWindow.location.href;
        const url = new URL(currentUrl);
        if (url.searchParams.has("preview-token")) {
            url.searchParams.delete("preview-token");
            iframe.contentWindow.history.replaceState(null, "", url);
        }
        updateCurrentPage(url);
        const preview_url = url.pathname + url.search;
        const preview_update = {
            url: preview_url,
            siteId: window.manager.siteId
        };
        UIStateManager.setTabState("preview", preview_update);
        updateStateButton();
        EventBus.emit("preview:loaded", {});
    }
    catch (e) {
        console.log(e);
    }
};
const updateCurrentPage = (url) => {
    const pagePath = document.getElementById("cms-current-page-path");
    if (!pagePath) {
        return;
    }
    const displayUrl = new URL(url);
    displayUrl.searchParams.delete("preview");
    displayUrl.searchParams.delete("preview-token");
    displayUrl.searchParams.delete("nocache");
    displayUrl.searchParams.delete("variant");
    const displayPath = `${displayUrl.pathname}${displayUrl.search}${displayUrl.hash}`;
    pagePath.textContent = displayPath;
    pagePath.closest(".cms-current-page")?.setAttribute("title", displayUrl.href);
};
// DOMContentLoaded  end
