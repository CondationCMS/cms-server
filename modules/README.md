# Core modules

The `ui-module` and `api-module` projects use the CMS module archetype layout. Each has an `api` project for its shared Java contracts and a `module` project that builds a module ZIP.

Build and extract both modules into `test-server/modules` from the repository root.

```sh
mvn -pl ":ui-module,:api-module" -am -Pdev package
```

The ZIPs are in each `module/target` directory. The server distribution built with `-Pdist` also includes both modules. Run the integration tests with `mvn -pl integration-tests -am clean install` so they unpack the freshly built module ZIPs into `integration-tests/target/test-server`.

For an offline test run with Chromium already installed by Playwright, set `PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD=1`. If the browser cache is in a custom location, set `PLAYWRIGHT_BROWSERS_PATH` to that directory.

Add `ui-module` to the site's `[modules].active` list to enable the manager. Add `api-module` to enable the HTTP API, including JavaScript API routes. List modules that should only run in a particular environment in `site-<env>.toml`. These are added to the modules in `site.toml`. Restart the server after changing the active modules. The `[ui]` settings still configure manager behavior such as two-factor authentication.

A Java module that contributes manager actions, apps, localization, or RPC methods declares `com.condation.cms.modules:ui-module-api` with Maven scope `provided` and `api.imports=ui-module` in `module.properties`. For HTTP endpoints, use `com.condation.cms.modules:api-module-api` with scope `provided` and `api.imports=api-module`. Extend `com.condation.cms.api.extensions.http.APIHandlerExtensionPoint` and register your routes relative to `/api`.

The shared content schema lives in `cms-api`. Java modules use `com.condation.cms.api.ui.elements.ContentTypes` and its content type, form, and field definitions with the `system/contentTypes/register` hook. The manager and the HTTP API read the same definitions, including the HTTP field selection in `ApiDefinition`.

Modules that register manager permissions use `Permission` and `PermissionRegistry` from `com.condation.cms.api.ui.auth` in the UI shared API. `UIPermissions` holds the manager permission keys. Shared keys, including workflow permissions, are defined by `com.condation.cms.api.auth.Permissions`.

Use `WorkflowStatusFeature` for publication status. The server provides it in the request and site module contexts. The UI module installs the standard publish and unpublish transitions as a `WorkflowFeature` in the site module context.

Use `@Extension(requires = "ui-module", value = ...)` or `@Extension(requires = "api-module", value = ...)` for an optional integration. Activate the provider and consumer on the same site. The `example-module` shows both integrations.
