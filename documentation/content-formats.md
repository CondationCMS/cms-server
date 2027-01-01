# Content formats and renderers

The document chooses the syntax of its body. The site chooses the renderer for that syntax.
Documents without `content.format` use Markdown. Existing Markdown files need no changes.
The file extension stays `.md`, and `content.type` continues to control the response MIME type.

## Choose a format

With an HTML provider installed, a page can keep literal asterisks in its body.

```markdown
---
title: Example
content:
  format: html
---

<p>Keep **these asterisks**.</p>
```

Only Markdown ships with the server. The HTML provider used in tests passes the parsed
body through unchanged. Subsequent pipeline steps and the page template still run.
Pages, variants, sections, collection details and taxonomy documents use their own metadata.
For example, a section without a format on an HTML page still uses Markdown.
An explicit `excerpt` takes precedence in lists. Otherwise each entry's renderer produces its teaser.

## Select providers

The following `site.toml` assumes an installed HTML provider named `plain`.

```toml
[content]
template = false
shortcodes = true

[content.renderers]
markdown = "system"
html = "plain"
```

The equivalent `site.yaml` is

```yaml
content:
  template: false
  shortcodes: true
  renderers:
    markdown: system
    html: plain
```

* Markdown selection uses `content.renderers.markdown`, then the legacy `markdown.engine`, then `system`.
* Other formats with exactly one provider are selected automatically. Choose a provider explicitly
  when several implementations support the same format.
* Format and provider names are case-sensitive. Duplicate pairs, missing configured providers
  and ambiguous selections fail site initialization. Restart the site to apply provider changes.
* An unsupported body format produces a rendering error identifying the document and format.
  Remove the field to use Markdown. A top-level `format` field has no special meaning.

## Body processing

The site controls two optional steps. The order and priorities on `system/content/filter`
stay fixed when either step is disabled.

| Priority | Step | Setting | Default |
|---|---|---|---|
| 10 | Render the document body in its selected format | Always enabled | On |
| 15 | Evaluate template expressions in the rendered body | `content.template` | `false` |
| 20 | Expand shortcodes | `content.shortcodes` | `true` |

Use boolean values for both settings. A structured renderer receives its input before
template evaluation or shortcode expansion. A body template can generate shortcodes.
The HTML returned by a shortcode does not go through the body template again.
The outer page template and the final HTML hooks run independently of both switches.

### Migrate from `content.pipeline`

Sites with an existing non-empty list keep its order and priorities during the transition
and receive a deprecation warning. The legacy name `markdown` still aliases `content`.
Only the first occurrence of either renderer step runs.

Remove the list to use the defaults, or set one or both switches. **Either switch overrides
the entire legacy list**, including a list inherited from a base configuration.
The other switch uses its default unless set elsewhere in the site configuration.

| Previous list | Migration |
|---|---|
| `["markdown", "shortCodes"]` | Remove the list. |
| `["content"]` | Set `content.shortcodes = false`. |
| `["content", "template", "shortCodes"]` | Set `content.template = true`. Check custom filter priorities. |
| `["content", "template"]` | Set `content.template = true` and `content.shortcodes = false`. |

For other orders, review any dependence on a renderer receiving expanded shortcodes
or a template evaluating handler output. Sites that omitted rendering need a suitable
pass-through provider to keep raw bodies unchanged after migration.

## Explicit Markdown

The template function `cms.markdown.render(...)`, the `markdown` filter and the shortcode
attribute `render-markdown="true"` always use the selected Markdown implementation.
The attribute converts the inner content before the handler runs. The handler returns HTML.

## Add a renderer in a module

Generate a provider with the [Maven plugin](maven-plugin.md).

```sh
mvn condation:add -Dcondation.add.type=content-format-renderer \
  -Dcondation.add.name=MyProvider -Dcondation.add.package=example \
  -Dcondation.add.options=format=html,name=plain
```

Implement `ContentFormatRendererProviderExtensionPoint` and register it with
`@Extension(ContentFormatRendererProviderExtensionPoint.class)`. Supply `getFormat()`,
`getName()` and `getRenderer()`. Each selected provider supplies a site-owned
`ContentFormatRenderer` with `render(String)`, `excerpt(String, int)` and optional `close()`.
Support concurrent calls, keep caches isolated by site and implementation, and preserve
shortcode markup that should be processed later. The site closes each selected instance once.

Modules can borrow another renderer during rendering through the module or request context.
Resolve it after site initialization, outside provider construction.

```java
var registry = context.get(ContentFormatRendererRegistryFeature.class).registry();
String html = registry.getRenderer("markdown").render(blockText);
```

This call skips the global pipeline, hooks and shortcode expansion. The same feature is
exported in `features.mjs`. Existing `MarkdownRendererProviderExtensionPoint` registrations,
`MarkdownRenderer` injection and `MarkdownRendererFeature` continue to work.
When migrating a provider, switch its annotation and base class together and register it only once.
