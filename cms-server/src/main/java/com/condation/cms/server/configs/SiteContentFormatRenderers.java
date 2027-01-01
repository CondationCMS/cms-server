package com.condation.cms.server.configs;

/*-
 * #%L
 * CMS Server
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

import com.condation.cms.api.SiteProperties;
import com.condation.cms.api.content.ContentFormatRenderer;
import com.condation.cms.api.content.ContentFormatRendererRegistry;
import com.condation.cms.api.extensions.ContentFormatRendererProviderExtensionPoint;
import com.condation.cms.api.extensions.MarkdownRendererProviderExtensionPoint;
import com.condation.cms.api.markdown.MarkdownRenderer;
import com.condation.modules.api.ModuleManager;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;

/** One immutable selection per running site, published after module activation. */
@Slf4j
public final class SiteContentFormatRenderers implements ContentFormatRendererRegistry, AutoCloseable {

    private volatile Map<String, ContentFormatRenderer> renderers = Map.of();

    public synchronized void initialize(SiteProperties site, ModuleManager modules) {
        if (!renderers.isEmpty()) {
            throw new IllegalStateException("Renderers already initialized for " + site.id());
        }
        var providers = new TreeMap<String, Map<String, Supplier<ContentFormatRenderer>>>();
        for (var provider : modules.extensions(ContentFormatRendererProviderExtensionPoint.class)) {
            register(providers, provider.getFormat(), provider.getName(), provider::getRenderer);
        }
        // The module loader indexes services by their exact extension point class.
        for (var provider : modules.extensions(MarkdownRendererProviderExtensionPoint.class)) {
            register(providers, MARKDOWN, provider.getName(), provider::getRenderer);
        }

        var names = new TreeMap<>(site.contentRenderers());
        names.computeIfAbsent(MARKDOWN, _ -> Objects.requireNonNullElse(site.markdownEngine(), "system"));
        providers.forEach((format, choices) -> {
            if (!names.containsKey(format)) {
                if (choices.size() != 1) {
                    throw new IllegalArgumentException("Site " + site.id() + " must select content.renderers."
                            + format + " from " + choices.keySet());
                }
                names.put(format, choices.keySet().iterator().next());
            }
        });
        names.forEach((format, name) -> {
            if (!providers.getOrDefault(format, Map.of()).containsKey(name)) {
                throw new IllegalArgumentException("Site " + site.id() + " has no provider '" + name
                        + "' for content.renderers." + format);
            }
        });

        var selected = new TreeMap<String, ContentFormatRenderer>();
        boolean initialized = false;
        try {
            names.forEach((format, name) -> selected.put(format, Objects.requireNonNull(
                    providers.get(format).get(name).get(), "Missing renderer for " + format + "/" + name)));
            renderers = Map.copyOf(selected);
            initialized = true;
        } finally {
            if (!initialized) {
                closeRenderers(selected);
            }
        }
    }

    private static void register(Map<String, Map<String, Supplier<ContentFormatRenderer>>> providers,
            String format, String name, Supplier<ContentFormatRenderer> factory) {
        if (format == null || format.isBlank() || name == null || name.isBlank()) {
            throw new IllegalArgumentException("Renderer format and provider name must be non-empty");
        }
        if (providers.computeIfAbsent(format, _ -> new TreeMap<>()).putIfAbsent(name, factory) != null) {
            throw new IllegalArgumentException("Duplicate renderer provider for " + format + "/" + name);
        }
    }

    @Override
    public ContentFormatRenderer getRenderer(String format) {
        var renderer = renderers.get(format);
        if (renderer == null) {
            throw new IllegalArgumentException("Unsupported format '" + format + "'. Available: " + getSupportedFormats());
        }
        return renderer;
    }

    @Override
    public Set<String> getSupportedFormats() {
        return renderers.keySet();
    }

    /** Legacy DI, template helpers and shortcodes always use this site's Markdown choice. */
    MarkdownRenderer markdownRenderer() {
        var delegate = getRenderer(MARKDOWN);
        if (delegate instanceof MarkdownRenderer markdown) {
            return markdown;
        }
        return new MarkdownRenderer() {
            @Override public String render(String content) { return delegate.render(content); }
            @Override public String excerpt(String content, int length) { return delegate.excerpt(content, length); }
        };
    }

    @Override
    public synchronized void close() {
        var previous = renderers;
        renderers = Map.of();
        closeRenderers(previous);
    }

    private static void closeRenderers(Map<String, ContentFormatRenderer> selected) {
        var closed = Collections.newSetFromMap(new IdentityHashMap<ContentFormatRenderer, Boolean>());
        for (var renderer : selected.values()) {
            if (closed.add(renderer)) {
                try {
                    renderer.close();
                } catch (RuntimeException ex) {
                    log.error("Failed to close content renderer {}", renderer, ex);
                }
            }
        }
    }
}
