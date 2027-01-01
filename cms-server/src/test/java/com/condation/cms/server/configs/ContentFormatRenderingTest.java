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

import com.condation.cms.api.cache.CacheManager;
import com.condation.cms.api.configuration.Configuration;
import com.condation.cms.api.configuration.configs.SiteConfiguration;
import com.condation.cms.api.content.ContentFormatException;
import com.condation.cms.api.content.ContentFormatRenderer;
import com.condation.cms.api.content.ContentFormatRendererRegistry;
import com.condation.cms.api.db.ContentNode;
import com.condation.cms.api.feature.features.ConfigurationFeature;
import com.condation.cms.api.feature.features.ContentFormatRendererRegistryFeature;
import com.condation.cms.api.feature.features.HookSystemFeature;
import com.condation.cms.api.feature.features.SitePropertiesFeature;
import com.condation.cms.api.feature.features.TemplateEngineFeature;
import com.condation.cms.api.hooks.Hooks;
import com.condation.cms.api.mapper.ContentNodeMapper;
import com.condation.cms.api.repository.ContentDocument;
import com.condation.cms.api.repository.ContentRepository;
import com.condation.cms.api.request.RequestContext;
import com.condation.cms.api.request.RequestContextScope;
import com.condation.cms.api.template.TemplateEngine;
import com.condation.cms.api.utils.NodeUtil;
import com.condation.cms.content.RenderContext;
import com.condation.cms.content.markdown.module.CachedCMSMarkdownRenderer;
import com.condation.cms.content.pipeline.ContentPipelineFactory;
import com.condation.cms.content.shortcodes.ShortCodeParser;
import com.condation.cms.content.shortcodes.ShortCodes;
import com.condation.cms.content.template.functions.MarkdownFunction;
import com.condation.cms.core.cache.LocalCacheProvider;
import com.condation.cms.hooksystem.CMSHookSystem;
import com.condation.cms.server.host.HtmlTestProvider;
import com.condation.cms.templates.filter.impl.MarkdownFilter;
import com.condation.cms.test.TestSiteProperties;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;
import org.apache.commons.jexl3.JexlBuilder;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ContentFormatRenderingTest {

	private final CachedCMSMarkdownRenderer markdown = new CachedCMSMarkdownRenderer(
			new CacheManager(new LocalCacheProvider()).get("markdown", new CacheManager.CacheConfig(50L, Duration.ofMinutes(1))));
	private final ContentFormatRenderer html = new HtmlTestProvider().getRenderer();
	private final ContentFormatRendererRegistry registry = mock(ContentFormatRendererRegistry.class);
	private final CMSHookSystem hooks = new CMSHookSystem();

	private RequestContext legacyRequest(String... steps) {
		return request(Map.of("content.pipeline", List.of(steps)));
	}

	private RequestContext request(Map<String, Object> settings) {
		when(registry.getRenderer("markdown")).thenReturn(markdown);
		when(registry.getRenderer("html")).thenReturn(html);
		var site = new TestSiteProperties(settings);
		var config = new Configuration();
		config.add(SiteConfiguration.class, new SiteConfiguration(site));
		var shortcodes = ShortCodes.builder(new ShortCodeParser(new JexlBuilder().create(), markdown))
				.register("box", params -> "<div>" + params.get("_content") + "</div>")
				.register("inner", params -> params.get("_content").toString())
				.register("literal", params -> "<code>**literal** {{value}} [[box]]x[[/box]]</code>").build();
		var context = new RequestContext();
		context.add(HookSystemFeature.class, new HookSystemFeature(hooks));
		context.add(ConfigurationFeature.class, new ConfigurationFeature(config));
		context.add(SitePropertiesFeature.class, new SitePropertiesFeature(site));
		context.add(ContentFormatRendererRegistryFeature.class, new ContentFormatRendererRegistryFeature(registry));
		context.add(RenderContext.class, new RenderContext(shortcodes, null));
		return context;
	}

	private ContentNode node(String format) {
		return new ContentNode("test.md", "/test", "test.md",
				format == null ? Map.of() : Map.of("content", Map.of("format", format)));
	}

	private String render(RequestContext request, String format, String body) {
		var node = node(format);
		return ContentPipelineFactory.create(request, new TemplateEngine.Model(node, request), node.path(), node.data())
				.process(body);
	}

	@Test
	void identicalBodiesStayIsolatedWithCacheAndParallelCalls() {
		var context = request(Map.of());
		var body = "Hello **world**!";
		String expected = "<p>Hello <strong>world</strong>!</p>";
		assertThat(render(context, null, body)).isEqualTo(expected);
		assertThat(markdown.isCached(body)).isTrue();
		IntStream.range(0, 40).parallel().forEach(i -> {
			boolean useHtml = i % 2 == 0;
			assertThat(render(context, useHtml ? "html" : "markdown", body)).isEqualTo(useHtml ? body : expected);
		});
	}

	@Test
	void excerptsUseTheSelectedRendererUnlessTheNodeProvidesText() {
		var body = "<p>Hello <em>world</em></p>";
		var manual = new ContentNode("intro.md", "/intro", "intro.md", Map.of("excerpt", "Welcome"));
		assertThat(NodeUtil.excerpt(node("html"), body, 5, html)).isEqualTo("Hello");
		assertThat(NodeUtil.excerpt(manual, body, 4, html)).isEqualTo("Welc");
	}

	@Test
	void mixedListUsesEachNodesFormatAndSkipsLoadingManualTeasers() throws Exception {
		var context = request(Map.of("content.shortcodes", false));
		var repository = mock(ContentRepository.class);
		var mapper = new ContentNodeMapper(repository);
		var manual = new ContentNode("manual.md", "/manual", "manual.md", Map.of("excerpt", "A😀B"));
		var md = node("markdown");
		var implicit = node(null);
		var raw = node("html");
		for (var node : List.of(md, implicit, raw)) {
			when(repository.load(node)).thenReturn(Optional.of(new ContentDocument(node, "**hello**")));
		}
		assertThat(List.of(implicit, md, raw).stream().map(n -> mapper.toListNode(n, context).content()))
				.containsExactly("hello", "hello", "**hello**");
		assertThat(mapper.toListNode(manual, context, 2).content()).isEqualTo("A😀");
		verify(repository, never()).load(manual);
		assertThat(html.excerpt("<p>Some <em>text</em></p>", 100)).isEqualTo("Some text");
	}

	@Test
	void fixedOrderRendersStructuredInputBeforeTemplateAndShortcodes() throws Exception {
		var context = request(Map.of("content.template", true));
		var body = "{\"text\": \"[[box]]source[[/box]]\"}";
		var renderer = mock(ContentFormatRenderer.class);
		when(registry.getRenderer("blocks")).thenReturn(renderer);
		when(renderer.render(body)).thenReturn("rendered");
		var templates = mock(TemplateEngine.class);
		when(templates.renderFromString(eq("rendered!"), any())).thenReturn("[[box]]{{literal}}[[/box]]");
		context.add(TemplateEngineFeature.class, new TemplateEngineFeature(templates));
		hooks.<String>registerFilter(Hooks.CONTENT_FILTER.hook(), ctx -> ctx.value() + "!", 12);
		hooks.<String>registerFilter(Hooks.CONTENT_FILTER.hook(), ctx -> ctx.value().replace("literal", "final"), 18);
		assertThat(render(context, "blocks", body)).isEqualTo("<div>{{final}}</div>");
		verify(renderer).render(body);
		verify(templates).renderFromString(eq("rendered!"), any());
		verifyNoMoreInteractions(renderer, templates);
	}

	@Test
	void switchesAreIndependentAndRendererIsMandatory() throws Exception {
		var templates = mock(TemplateEngine.class);
		var context = request(Map.of("content.shortcodes", false, "content.template", false,
				"content.pipeline", List.of("shortCodes")));
		context.add(TemplateEngineFeature.class, new TemplateEngineFeature(templates));
		assertThat(render(context, "markdown", "**text**")).isEqualTo("<p><strong>text</strong></p>");
		assertThat(render(context, "html", "[[box]]text[[/box]]")).isEqualTo("[[box]]text[[/box]]");
		verifyNoInteractions(templates);

		context = request(Map.of("content.template", true, "content.shortcodes", false));
		context.add(TemplateEngineFeature.class, new TemplateEngineFeature(templates));
		when(templates.renderFromString(eq("body"), any())).thenReturn("[[box]]text[[/box]]");
		assertThat(render(context, "html", "body")).isEqualTo("[[box]]text[[/box]]");
	}

	@Test
	void defaultShortcodePriorityStaysBetweenCustomFilters() {
		var context = request(Map.of());
		hooks.<String>registerFilter(Hooks.CONTENT_FILTER.hook(), ctx -> ctx.value().replace("box", "inner"), 18);
		hooks.<String>registerFilter(Hooks.CONTENT_FILTER.hook(), ctx -> ctx.value().replace("text", "done"), 21);
		assertThat(render(context, "html", "[[box]]text[[/box]]")).isEqualTo("done");
	}

	@Test
	void aliasesRespectTemplateShortcodeAndCustomHookOrder() throws Exception {
		var context = legacyRequest("template", "unknown", "markdown", "content", "shortCodes");
		var templates = mock(TemplateEngine.class);
		when(templates.renderFromString(anyString(), any())).thenReturn("[[box]]start[[/box]]");
		context.add(TemplateEngineFeature.class, new TemplateEngineFeature(templates));
		hooks.<String>registerFilter(Hooks.CONTENT_FILTER.hook(), ctx -> ctx.value().replace("start", "middle"), 15);
		hooks.<String>registerFilter(Hooks.CONTENT_FILTER.hook(), ctx -> ctx.value().replace("middle", "after"), 25);
		var counting = spy(html);
		when(registry.getRenderer("html")).thenReturn(counting);
		assertThat(render(context, "html", "input")).isEqualTo("<div>after</div>");
		verify(counting).render("[[box]]middle[[/box]]");
		verifyNoMoreInteractions(counting);
		assertThat(render(legacyRequest("markdown"), "html", "a")).isEqualTo("a");
		assertThat(render(legacyRequest("shortCodes"), "markdown", "**raw**")).isEqualTo("**raw**");
	}

	@Test
	void legacyShortcodesRunOnceAfterTheRendererAndTemplate() throws Exception {
		var context = legacyRequest("shortCodes", "markdown", "shortCodes", "template");
		var renderer = mock(ContentFormatRenderer.class);
		when(registry.getRenderer("html")).thenReturn(renderer);
		when(renderer.render("[[literal /]]")).thenReturn("rendered [[literal /]]");
		var templates = mock(TemplateEngine.class);
		context.add(TemplateEngineFeature.class, new TemplateEngineFeature(templates));
		when(templates.renderFromString(eq("rendered [[literal /]]"), any())).thenReturn("[[literal /]]");

		assertThat(render(context, "html", "[[literal /]]"))
				.isEqualTo("<code>**literal** {{value}} [[box]]x[[/box]]</code>");
		verify(renderer).render("[[literal /]]");
		verify(templates).renderFromString(eq("rendered [[literal /]]"), any());
		verifyNoMoreInteractions(renderer, templates);
	}

	@Test
	void explicitMarkdownAndNestedShortcodesWorkOnHtmlWithoutRestartingThePipeline() {
		var context = request(Map.of());
		String nested = "[[inner]]**word**[[/inner]][[/box]]";
		assertThat(render(context, "html", "[[box]]" + nested)).isEqualTo("<div>**word**</div>");
		assertThat(render(context, "html", "[[box render-markdown=\"true\"]]" + nested))
				.isEqualTo("<div>**word**</div>");
		assertThat(render(context, "html", "[[box]][[inner render-markdown=true]]**word**[[/inner]][[/box]]"))
				.isEqualTo("<div><p><strong>word</strong></p></div>");
		assertThat(render(context, "html", "[[box render-markdown=true]]**parent** [[literal /]][[/box]]"))
				.contains("<strong>parent</strong>")
				.contains("<code>**literal** {{value}} [[box]]x[[/box]]</code>");
		hooks.<String>registerFilter(Hooks.CONTENT_FILTER.hook(), ctx -> "unexpected", 5);
		ScopedValue.where(RequestContextScope.REQUEST_CONTEXT, context).run(() -> {
			String expected = "<p><strong>word</strong></p>";
			assertThat(new MarkdownFilter().apply("**word**")).isEqualTo(expected);
			assertThat(new MarkdownFunction(markdown).render("**word**")).isEqualTo(expected);
			assertThat(registry.getRenderer("markdown").render("**word**")).isEqualTo(expected);
		});
	}

	@Test
	void unknownFormatAndFailedRendererNeverPassThroughRawContent() {
		var context = request(Map.of());
		when(registry.getRenderer("unknown")).thenThrow(new IllegalArgumentException("Unsupported format"));
		assertThatThrownBy(() -> render(context, "unknown", "raw")).isInstanceOf(ContentFormatException.class)
				.hasMessageContaining("test.md").hasMessageContaining("unknown");
		var broken = mock(ContentFormatRenderer.class);
		when(registry.getRenderer("broken")).thenReturn(broken);
		when(broken.render("raw")).thenThrow(new IllegalStateException("failed"));
		assertThatThrownBy(() -> render(context, "broken", "raw")).isInstanceOf(ContentFormatException.class)
				.hasMessageContaining("test.md").hasMessageContaining("broken").hasMessageContaining("failed");
	}
}
