package com.condation.cms.content;

/*-
 * #%L
 * integration-tests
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



import com.condation.cms.MockModuleManager;
import com.condation.cms.TestDirectoryUtils;
import com.condation.cms.TestHelper;
import com.condation.cms.TestTemplateEngine;
import com.condation.cms.api.Constants;
import com.condation.cms.api.SiteProperties;
import com.condation.cms.api.configuration.Configuration;
import com.condation.cms.api.configuration.configs.SiteConfiguration;
import com.condation.cms.api.content.ContentFormatException;
import com.condation.cms.api.content.ContentFormatRenderer;
import com.condation.cms.api.content.ContentFormatRendererRegistry;
import com.condation.cms.api.db.ContentNode;
import com.condation.cms.api.db.cms.ReadOnlyFile;
import com.condation.cms.api.repository.ContentDocument;
import com.condation.cms.api.repository.ContentResource;
import com.condation.cms.api.repository.Section;
import com.condation.cms.content.markdown.module.CMSMarkdownRenderer;
import java.util.List;
import com.condation.cms.api.template.TemplateEngine;
import com.condation.cms.api.repository.ContentRepository;
import com.condation.cms.core.eventbus.DefaultEventBus;
import com.condation.cms.filesystem.FileDB;
import com.condation.cms.filesystem.FileSystemContentRepository;
import com.condation.cms.filesystem.FileSystemContentStore;
import com.condation.cms.filesystem.NIOReadOnlyFile;
import com.condation.cms.template.TemplateEngineTest;
import com.condation.cms.test.TestSiteProperties;
import com.condation.modules.api.ModuleManager;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 *
 * @author t.marx
 */
@ExtendWith(MockitoExtension.class)
public class ContentRendererNGTest extends TemplateEngineTest {
	
	static DefaultContentRenderer contentRenderer;
	
	static ModuleManager moduleManager = new MockModuleManager();
	static FileDB db;
	static ContentRepository contentRepository;
	static Path hostBase;
	
	@BeforeAll
	public static void beforeClass () throws IOException {
		
		hostBase = Path.of("target/test-" + System.currentTimeMillis());
		TestDirectoryUtils.copyDirectory(Path.of("hosts/test"), hostBase);
		
		var contentParser = new DefaultContentParser();
		var config = new Configuration();
		var siteConfigMock = Mockito.mock(SiteConfiguration.class);
		var sitePropsMock = Mockito.mock(SiteProperties.class);
		Mockito.when(sitePropsMock.id()).thenReturn("test-site");
		Mockito.when(siteConfigMock.siteProperties()).thenReturn(sitePropsMock);
		config.add(SiteConfiguration.class, siteConfigMock);
		db = new FileDB(hostBase, new DefaultEventBus(), (file) -> {
			try {
				ReadOnlyFile cmsFile = new NIOReadOnlyFile(file, hostBase.resolve(Constants.Folders.CONTENT));
				return contentParser.parseMeta(cmsFile);
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		}, config);
		db.init();
		TemplateEngine templates = new TestTemplateEngine(db);
		contentRepository = new FileSystemContentRepository(
				db.getContent(), db.getFileSystem(),
				new FileSystemContentStore(db.getFileSystem()), contentParser);
		
		contentRenderer = new DefaultContentRenderer(() -> templates,
				db, 
				new TestSiteProperties(Map.of()), 
				moduleManager,
				contentRepository,
				db.getCollectionRepository());
	}
	@AfterAll
	public static void shutdown () throws Exception {
		db.close();
	}

	@Test
	public void testSomeMethod() throws IOException {
		var expectedHTML = """
                     <html>
                     	<head>
                     		<title>StartseiteView</title>
                     	</head>
						<body>
                            Und hier der Inhalt
						</body>
                     </html>
                     """;
		var content = contentRenderer.render(
				contentRepository.load(contentRepository.get("test.md").orElseThrow()).orElseThrow(),
				TestHelper.requestContext(), Map.of());
		
		Assertions.assertThat(content).isEqualToIgnoringWhitespace(expectedHTML);
	}
	
	@Test
	void unsupportedSectionFormatFailsWithSectionPathAndFormat() throws Exception {
		var section = new Section("test.sidebar.md", "test.md", "sidebar",
				Map.of("template", "test.ftl", "content", Map.of("format", "unknown")), "body");
		var registry = Mockito.mock(ContentFormatRendererRegistry.class);
		Mockito.when(registry.getRenderer("markdown")).thenReturn(new CMSMarkdownRenderer());
		Mockito.when(registry.getRenderer("unknown")).thenThrow(new IllegalArgumentException("Unsupported format"));
		try (var context = TestHelper.requestContext(registry)) {
			Assertions.assertThatThrownBy(() -> contentRenderer.renderSections(List.of(section), context))
					.isInstanceOf(ContentFormatException.class)
					.hasMessageContaining(section.id()).hasMessageContaining("unknown");
		}
	}

	@Test
	void sectionUsesItsOwnFrontmatterAndDoesNotChangeThePageFormat() throws Exception {
		var resource = Mockito.mock(ContentResource.class);
		Mockito.when(resource.path()).thenReturn("test.sidebar.md");
		Mockito.when(resource.content()).thenReturn("""
				---
				template: test.ftl
				content:
				  format: html
				---
				**hello**
				""");
		var parsed = new DefaultContentParser().parse(resource);
		var section = new Section(resource.path(), "test.md", "sidebar", parsed.meta(), parsed.content());
		var registry = Mockito.mock(ContentFormatRendererRegistry.class);
		var html = Mockito.mock(ContentFormatRenderer.class);
		Mockito.when(html.render(parsed.content())).thenReturn(parsed.content());
		Mockito.when(registry.getRenderer("html")).thenReturn(html);
		Mockito.when(registry.getRenderer("markdown")).thenReturn(new CMSMarkdownRenderer());
		try (var context = TestHelper.requestContext(registry)) {
			var entries = contentRenderer.renderSections(List.of(section), context);
			Assertions.assertThat(entries.get("sidebar").getFirst().content()).contains("**hello**");
			var page = new ContentNode("test.md", "/test", "test.md", Map.of("template", "test.ftl"));
			var rendered = contentRenderer.render(new ContentDocument(page, parsed.content()), context, entries);
			Assertions.assertThat(rendered).contains("<strong>hello</strong>");
			Mockito.verify(html).render(parsed.content());
		}
	}

	@Test
	public void test_subfolder() throws IOException {
		var expectedHTML = """
                     <html>
                     	<head>
                     		<title>ProduktSeite</title>
                     	</head>
						<body>
							Das ist ein Produkt!
                     	</body>
                     </html>
                     """;
		var content = contentRenderer.render(
				contentRepository.load(contentRepository.get("products/test.md").orElseThrow()).orElseThrow(),
				TestHelper.requestContext(), Map.of());
		
		Assertions.assertThat(content).isEqualToIgnoringWhitespace(expectedHTML);
	}
}
