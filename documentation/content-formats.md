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
pipeline = ["content", "shortCodes"]

[content.renderers]
markdown = "system"
html = "plain"
```

The equivalent `site.yaml` is

```yaml
content:
  pipeline: [content, shortCodes]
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

## Pipeline and explicit Markdown

The default pipeline runs `content`, then `shortCodes`. The legacy step `markdown` aliases
`content` even on non-Markdown documents. Only the first occurrence of either name runs.
Custom pipelines can omit body rendering, reorder steps or enable `template`.
The `system/content/filter` hook keeps the configured order with priorities 10, 20, and so on.
If `shortCodes` precedes `content`, the body renderer receives the expanded HTML.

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
