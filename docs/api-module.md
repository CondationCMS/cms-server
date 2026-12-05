# Enable the read-only API for a site

The bundled `api-module` provides HTTP endpoints for page content, collections, stored menus, navigation, and content queries. The API is currently experimental. These steps apply to one site under `hosts/<site>/`.

## 1. Install the module

The standard distribution ships `api-module` under `modules/api-module`. For other installations, extract `api-module-bin.zip` into `modules/api-module`.

## 2. Activate the module

Add `"api-module"` to the existing `[modules].active` list in `hosts/<site>/site.toml`:

```toml
[modules]
active = ["api-module"]
```

Keep the other module IDs already active for the site. The API module registers `/api/*` through the site's standard module routing and serves the built-in endpoints and JavaScript routes registered with `system/server/api/route`. The server applies the site's HTTP authentication rules before dispatching requests to the module. The `path` and `_links` fields in content responses are outside the configurable `data` object.

Java modules can reference the route hook as `com.condation.cms.api.extensions.http.ApiHooks.ROUTE` from the API module's shared JAR.

The test server's demo site already activates the module. Its page and collection field lists are defined in `test-server/themes/demo/extensions/theme.manager.js`.

To activate the module only in one environment, list it under `[modules].active` in `site-<env>.toml`. This list adds to the modules in `site.toml`.

## 3. Select public metadata fields in the content type hook

Add an `api.fields` list to each page definition whose metadata should appear in `GET /content/{path}`. Page definitions are registered in a site or theme JavaScript extension through `system/contentTypes/register`. For an existing page type, edit its current `registerPageTemplate` call rather than registering the same type a second time:

```js
$hooks.registerFilter("system/contentTypes/register", (contentTypes) => {
  contentTypes.registerPageTemplate({
    name: "Article",
    template: "article.html",
    forms: { /* existing form definitions */ },
    api: {
      fields: ["title", "description", "seo.description"]
    }
  });
  return contentTypes;
}); 
```

The API matches a page to its definition using the page's stored `template` metadata. The template must identify one registered page definition. `api.fields` takes precedence over the old site-wide `api.whitelist`. An empty `api.fields` list publishes no metadata fields. If a page has no matching definition or its definition has no `api` section, `api.whitelist` remains a compatibility fallback; without either setting, the `data` object is empty.

For collection JSON endpoints, add `api.fields` to each collection definition you want to publish:

```js
contentTypes.registerCollection({
  name: "blog",
  label: "Blog",
  forms: { /* existing form definitions */ },
  api: { fields: ["title", "description", "publish_date"] }
});
```

Collections without an `api` section are absent from the public list and return `404` on the collection endpoint. An empty `api.fields` list publishes entry IDs without metadata. The old site-wide `api.whitelist` does not apply to collections.

A `collections/<id>/` directory is enough for the repository to discover a collection. Add an entry in `hosts/<site>/config/collections.yaml` when the collection needs an HTML detail route, a source site, or a site-specific API visibility override. API publication still requires `api.fields` in the content type hook.

To explicitly hide a collection from the API for one site, add `api.enabled: false` to its existing entry in `hosts/<site>/config/collections.yaml`:

```yaml
collections:
  authors:
    api:
      enabled: false
    detail:
      route: /collections/authors/{slug}
      template: collections/author-detail.html
```

This setting overrides `api.fields` in the content type hook: the collection disappears from `GET /collections`, and `GET /collections/authors` returns `404`. The setting affects only the JSON API; the collection's HTML detail route and Manager access remain available. When `api.enabled` is omitted, the hook's `api` section determines visibility as before.

The bundled demo site uses this setting for `authors`. Its API collection list therefore contains `blog` but not `authors`.

Field entries are paths into a page's or collection entry's metadata:

| Entry | Effect |
| --- | --- |
| `title` | Includes the `title` field. |
| `seo.description` | Includes only `description` inside `seo`. |
| `seo.*` | Includes every field inside `seo`. |
| `tags.*` | Includes a list of primitive values. |
| `object.values.title` | Includes `title` from objects in the `object.values` list. |

Including a parent field such as `seo` exposes its entire value. Use wildcards such as `*` or `seo.*` only when every matching value may be public. Fields missing from a page do not appear in its response. Restart the server after changing the configuration, then check an endpoint as shown below.

## 4. Publish stored menus

Stored menus under `hosts/<site>/config/menus/` are private by default. To expose one through the JSON API, add `api.enabled: true` to that menu's YAML file:

```yaml
id: main
name: Main menu
api:
  enabled: true
items:
  - id: home
    type: link
    label: Home
    url: /
    target: _self
    enabled: true
    children: []
```

You can also toggle **Public API** in the Manager menu editor. The setting controls only the JSON menu endpoints; templates and Manager can still use a private menu. The demo site publishes its `main` menu. Only enabled items are returned, including in nested children. The `system/menu/{id}/items` filter is applied before disabled items are removed, just as it is for template rendering. Review that filter when publishing a menu because it can add items to the public result.

## 5. Call the API

The base address consists of the site's `baseurl`, its `context_path`, and `/api/v1/`. For `context_path = "/"`, an example is `http://localhost:2020/api/v1/`. For `context_path = "/de"`, it is `http://localhost:2020/de/api/v1/`.

| Method and path | Result |
| --- | --- |
| `GET /content/{path}` | A visible page with `path`, `_links`, and the selected metadata in `data`. The Markdown body is not included. |
| `GET /navigation/{path}` | A navigation tree starting at the specified page. Optional parameters: `start` (default `.`), `depth` (default `1`), and `contentType` (default `html`). |
| `GET /collections` | A `collections` array with the `id` and `label` of each explicitly published collection. |
| `GET /collections/{id}` | A page of visible collection entries. Each item contains its `id` and selected metadata in `data`. |
| `GET /menus` | A `menus` array containing the `id` and `name` of each published YAML menu. |
| `GET /menus/{id}` | A published menu with its nested enabled items. Optional `current=/path` marks matching internal links as current. |
| `POST /query` | A paginated content query. Each result contains `path`, `_links`, and the selected metadata in `data`. |

Collection pagination uses `page` (default `1`) and `size` (default `20`, maximum `100`) as query parameters. Both must be positive integers. The response has `totalItems`, `pageSize`, `totalPages`, `page`, and `items`. Unknown or unpublished collections return `404`; invalid pagination parameters return `400`.

For `POST /query`, put pagination in the JSON body as `"page": {"number": 1, "size": 20}`. If omitted, the API returns the first 20 results. The maximum size is 100; page numbers and sizes must be positive integers. Invalid query bodies or pagination values return `400`. Query results use the same `api.fields` or legacy `api.whitelist` projection as `GET /content/{path}`.

Unknown or unpublished menus return `404`. The menu detail response includes `id`, `name`, and `items`; each item includes `id`, `type`, `label`, `url`, `target`, `enabled`, `children`, and `current`. Without `current`, every item has `current: false`. `current` must be a single internal path beginning with `/`; invalid values return `400`. This parameter does not change template rendering, which still determines the current page from the request.

Examples for a site without an additional context path:

```bash
curl -i http://localhost:2020/api/v1/content/
curl -i http://localhost:2020/api/v1/content/about
curl -i 'http://localhost:2020/api/v1/navigation/?start=.&depth=2'
curl -i http://localhost:2020/api/v1/collections
curl -i 'http://localhost:2020/api/v1/collections/blog?page=1&size=2'
curl -i http://localhost:2020/api/v1/menus
curl -i http://localhost:2020/api/v1/menus/main
curl -i 'http://localhost:2020/api/v1/menus/main?current=/'
curl -i -X POST http://localhost:2020/api/v1/query \
  -H 'Content-Type: application/json' \
  -d '{"page":{"number":1,"size":10}}'
curl -i -X POST http://localhost:2020/api/v1/query \
  -H 'Content-Type: application/json' \
  -d '{"where":[{"field":"title","value":"About"}]}'
```

The bundled demo site has published `/` and `/about` pages. For the start page, `data` contains only `title`, `description`, and `seo.description`, as configured in the demo theme's content type hook. A missing or invisible page returns `404`. Query page numbers start at `1`.

To check the demo's explicit collection block, this request must return `404`:

```bash
curl -i 'http://localhost:2020/api/v1/collections/authors?page=1&size=20'
```

The demo also has published collection items with **rendered HTML detail pages** at these URLs:

```bash
curl -i http://localhost:2020/blog/2026/04/item_1
curl -i http://localhost:2020/collections/authors/thorsten
```

`POST /api/v1/query` searches page content, not collection items; a `contentType` value such as `blog` does not select the `blog` collection.

## Current limitations

- The API module does not require a Manager login for its endpoints. Review published fields before enabling the API on a publicly reachable site.
- Individual collection entries do not yet have JSON detail endpoints in this module.
- The old `manager/contentTypes/register` hook remains available as a deprecated alias for `system/contentTypes/register`. New registrations should use the new name.
