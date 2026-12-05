package com.condation.cms.modules.ui.auth;

/*-
 * #%L
 * CMS Auth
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

import com.condation.cms.api.auth.Permissions;
import com.condation.cms.api.ui.auth.UIPermissions;
import com.condation.cms.api.ui.auth.Permission;
import com.condation.cms.api.ui.auth.PermissionRegistry;
import com.condation.cms.auth.services.User;
import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

class AuthorizationServiceTest {

    private AuthorizationService authorizationService;

    @Test
    void updatesFromTwoSitesPreserveBothRoles(@TempDir Path serverHome) throws Exception {
        var firstSite = new RoleService(serverHome);
        var secondSite = new RoleService(serverHome);
        var firstRole = new Role("first", "First", Set.of(UIPermissions.CONTENT_EDIT));
        var secondRole = new Role("second", "Second", Set.of(UIPermissions.CONTENT_EDIT));
        var start = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var firstWrite = executor.submit(() -> {
                start.await();
                return firstSite.save(firstRole);
            });
            var secondWrite = executor.submit(() -> {
                start.await();
                return secondSite.save(secondRole);
            });
            start.countDown();
            firstWrite.get();
            secondWrite.get();
        }
        assertThat(firstSite.list()).contains(firstRole, secondRole);
    }

    @BeforeEach
    void setUp() {
        authorizationService = new AuthorizationService();
    }

    @Test
    void editorShouldHaveEditPermissionButNotPublishPermission() {
        User editor = new User("editor", "hash", new String[]{"editor"});

        assertThat(authorizationService.hasPermission(editor, UIPermissions.CONTENT_EDIT)).isTrue();
		assertThat(authorizationService.hasPermission(editor, UIPermissions.CACHE_INVALIDATE)).isFalse();
		assertThat(authorizationService.hasPermission(editor, Permissions.WORKFLOW_EXECUTE)).isTrue();
		assertThat(authorizationService.hasPermission(editor, Permissions.WORKFLOW_PUBLISH)).isFalse();
    }

    @Test
    void managerShouldHaveEditAndPublishPermissions() {
        User manager = new User("manager", "hash", new String[]{"manager"});

        assertThat(authorizationService.hasPermission(manager, UIPermissions.CONTENT_EDIT)).isTrue();
        assertThat(authorizationService.hasPermission(manager, UIPermissions.CACHE_INVALIDATE)).isTrue();
		assertThat(authorizationService.hasPermission(manager, UIPermissions.MENU_MANAGE)).isTrue();
		assertThat(authorizationService.hasPermission(manager, Permissions.WORKFLOW_EXECUTE)).isTrue();
		assertThat(authorizationService.hasPermission(manager, Permissions.WORKFLOW_PUBLISH)).isTrue();
    }

    @Test
    void adminShouldHaveAllCorePermissions() {
        User admin = new User("admin", "hash", new String[]{"admin"});

        assertThat(authorizationService.hasPermission(admin, UIPermissions.CONTENT_EDIT)).isTrue();
        assertThat(authorizationService.hasPermission(admin, UIPermissions.CACHE_INVALIDATE)).isTrue();
		assertThat(authorizationService.hasPermission(admin, UIPermissions.MENU_MANAGE)).isTrue();
    }

    @Test
    void hasAnyPermissionShouldWorkCorrectly() {
        User manager = new User("manager", "hash", new String[]{"manager"});

        assertThat(authorizationService.hasAnyPermission(manager, UIPermissions.CACHE_INVALIDATE, UIPermissions.CONTENT_EDIT)).isTrue();
        assertThat(authorizationService.hasAllPermissions(manager, UIPermissions.CACHE_INVALIDATE, "user.manage")).isFalse();
    }

    @Test
    void hasAllPermissionsShouldWorkCorrectly() {
        User admin = new User("admin", "hash", new String[]{"admin"});

        assertThat(authorizationService.hasAllPermissions(admin, UIPermissions.CACHE_INVALIDATE, UIPermissions.CONTENT_EDIT)).isTrue();
        assertThat(authorizationService.hasAllPermissions(admin, UIPermissions.CONTENT_EDIT, "unknown.permission")).isFalse();
    }

    @Test
    void customModulePermissionShouldBeRegisterable() {
        // Register a custom permission from a module
        PermissionRegistry.register(
                new Permission("blog.write", "Write blog posts")
        );

        // Extend role manually (ADMIN should conceptually have all, but for test we check via key set)
        User admin = new User("admin", "hash", new String[]{"admin"});

        assertThat(PermissionRegistry.get("blog.write")).isNotNull();
        // Admin does not automatically get blog.write unless Role.ADMIN is extended.
        assertThat(authorizationService.hasPermission(admin, "blog.write")).isFalse();
    }
}
