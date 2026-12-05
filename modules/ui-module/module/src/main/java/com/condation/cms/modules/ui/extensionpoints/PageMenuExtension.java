package com.condation.cms.modules.ui.extensionpoints;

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
import com.condation.cms.api.ui.auth.UIPermissions;
import com.condation.cms.api.extensions.HookSystemRegisterExtensionPoint;
import com.condation.cms.api.ui.annotations.ShortCut;
import com.condation.modules.api.annotation.Extension;
import com.condation.modules.api.annotation.Extensions;
import com.condation.cms.api.ui.extensions.UIActionsExtensionPoint;
import com.condation.cms.api.ui.extensions.UILocalizationExtensionPoint;
import java.util.Map;

/**
 *
 * @author t.marx
 */
@Extensions({
    @Extension(UIActionsExtensionPoint.class),
    @Extension(HookSystemRegisterExtensionPoint.class),
    @Extension(UILocalizationExtensionPoint.class)
})
public class PageMenuExtension extends HookSystemRegisterExtensionPoint implements UIActionsExtensionPoint, UILocalizationExtensionPoint {

    @ShortCut(
            id = "page-create",
            title = "Create new page",
            permissions = {UIPermissions.CONTENT_EDIT},
            hotkey = "ctrl-3",
            section = "Page",
            scriptAction = @com.condation.cms.api.ui.annotations.ScriptAction(module = "/manager/actions/page/create-page")
    )
    public void createPage() {
        // can be empty

    }

    @ShortCut(
            id = "page-edit-meta",
            title = "Edit page settings",
            permissions = {UIPermissions.CONTENT_EDIT},
            hotkey = "ctrl-2",
            section = "Page",
            scriptAction = @com.condation.cms.api.ui.annotations.ScriptAction(module = "/manager/actions/page/edit-page-settings")
    )
    public void pageSettings() {
        // can be empty
    }


    @ShortCut(
            id = "manager-assets",
            title = "Manage assets",
            permissions = {UIPermissions.CONTENT_EDIT},
            hotkey = "ctrl-4",
            section = "Assets",
            scriptAction = @com.condation.cms.api.ui.annotations.ScriptAction(module = "/manager/actions/page/manage-assets")
    )
    public void managMedia() {
        // can be empty
    }

    @ShortCut(
            id = "page-edit-alternates",
            title = "Edit page alternates",
            permissions = {UIPermissions.CONTENT_EDIT},
            hotkey = "ctrl-5",
            section = "Page",
            scriptAction = @com.condation.cms.api.ui.annotations.ScriptAction(module = "/manager/actions/page/alternates")
    )
    public void manageAlternates() {
        // can be empty
    }

    @ShortCut(
            id = "page-variants",
            title = "Page variants",
            permissions = {UIPermissions.CONTENT_EDIT},
            hotkey = "ctrl-6",
            section = "Page",
            scriptAction = @com.condation.cms.api.ui.annotations.ScriptAction(module = "/manager/actions/page/variants")
    )
    public void pageVariants() {
        // can be empty
    }

    @ShortCut(
            id = "page-variant-create",
            title = "Create page variant",
            permissions = {UIPermissions.CONTENT_EDIT},
            hotkey = "ctrl-7",
            section = "Page",
            scriptAction = @com.condation.cms.api.ui.annotations.ScriptAction(module = "/manager/actions/page/create-variant")
    )
    public void createPageVariant() {
        // can be empty
    }

    @ShortCut(
            id = "page-variant-selector",
            title = "Configure variant selection",
            permissions = {UIPermissions.CONTENT_EDIT},
            hotkey = "ctrl-8",
            section = "Page",
            scriptAction = @com.condation.cms.api.ui.annotations.ScriptAction(module = "/manager/actions/page/variant-selector")
    )
    public void configureVariantSelector() {
        // can be empty
    }

    @Override
    public Map<String, Map<String, String>> getLocalizations() {
        return Map.of(
                "de", Map.of(
                        "pageMenu", "Seite",
                        "page-create", "Neue Seite erstellen",
                        "page-edit-content", "Inhalt bearbeiten",
                        "page-edit-meta", "Metadaten bearbeiten",
                        "page-variants", "Seitenvarianten",
                        "page-variant-create", "Seitenvariante erstellen",
                        "page-variant-selector", "Variantenauswahl konfigurieren",
                        "language.de", "Deutsch",
                        "language.en", "Englisch"
                ),
                "en", Map.of(
                        "pageMenu", "Page",
                        "page-create", "Create new page",
                        "page-edit-content", "Edit content",
                        "page-edit-meta", "Edit metadata",
                        "page-variants", "Page variants",
                        "page-variant-create", "Create page variant",
                        "page-variant-selector", "Configure variant selection",
                        "language.de", "German",
                        "language.en", "English"
                )
        );
    }
}
