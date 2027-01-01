package com.condation.cms;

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


import com.condation.cms.api.SiteProperties;
import com.condation.cms.api.configuration.Configuration;
import com.condation.cms.api.configuration.configs.SiteConfiguration;
import com.condation.cms.api.content.ContentParser;
import com.condation.cms.api.feature.features.ConfigurationFeature;
import com.condation.cms.api.feature.features.ContentNodeMapperFeature;
import com.condation.cms.api.feature.features.ContentParserFeature;
import com.condation.cms.api.feature.features.HookSystemFeature;
import com.condation.cms.api.feature.features.InjectorFeature;
import com.condation.cms.api.content.ContentFormatRendererRegistry;
import com.condation.cms.api.feature.features.ContentFormatRendererRegistryFeature;
import com.condation.cms.api.feature.features.RequestFeature;
import com.condation.cms.api.feature.features.ServerPropertiesFeature;
import com.condation.cms.api.feature.features.SiteMediaServiceFeature;
import com.condation.cms.api.feature.features.SitePropertiesFeature;
import com.condation.cms.api.mapper.ContentNodeMapper;
import com.condation.cms.api.content.ContentFormatRenderer;
import com.condation.cms.api.request.RequestContext;
import com.condation.cms.content.RenderContext;
import com.condation.cms.content.shortcodes.ShortCodeParser;
import com.condation.cms.content.shortcodes.ShortCodes;

import com.condation.cms.core.configuration.ConfigurationFactory;
import com.condation.cms.core.configuration.properties.ExtendedServerProperties;
import com.condation.cms.extensions.request.RequestExtensions;
import com.condation.cms.media.FileMediaService;
import com.condation.cms.core.theme.DefaultTheme;
import com.condation.cms.hooksystem.CMSHookSystem;
import com.condation.cms.hooksystem.extensions.DBHooks;
import com.condation.cms.hooksystem.extensions.TemplateHooks;
import com.condation.cms.test.TestSiteProperties;
import com.condation.cms.api.injector.Injector;
import java.io.IOException;
import java.util.Map;
import org.apache.commons.jexl3.JexlBuilder;
import org.mockito.Mockito;

/**
 *
 * @author t.marx
 */
public abstract class TestHelper {

	public static ContentFormatRenderer getRenderer() {
		return new TestMarkdownRenderer();
	}

	public static RequestContext requestContext() throws IOException {
		return requestContext("");
	}

	public static RequestContext requestContext(String uri) throws IOException {
		return requestContext(uri, null, getRenderer(), null);
	}

	public static RequestContext requestContext(String uri, ContentParser contentParser,
			ContentFormatRenderer markdownRenderer, ContentNodeMapper contentMapper) throws IOException {
		var registry = Mockito.mock(ContentFormatRendererRegistry.class);
		Mockito.when(registry.getRenderer(ContentFormatRendererRegistry.MARKDOWN)).thenReturn(markdownRenderer);
		return createContext(uri, contentParser, registry, contentMapper);
	}

	public static RequestContext requestContext(ContentFormatRendererRegistry registry) throws IOException {
		return createContext("", null, registry, null);
	}

	private static RequestContext createContext(String uri, ContentParser contentParser,
			ContentFormatRendererRegistry registry, ContentNodeMapper contentMapper) throws IOException {
		RequestContext context = new RequestContext();
		
		var tagparser = new ShortCodeParser(new JexlBuilder().create(), registry.getRenderer(ContentFormatRendererRegistry.MARKDOWN));
		
		context.add(RequestFeature.class, new RequestFeature(uri, Map.of()));
		context.add(RequestExtensions.class, new RequestExtensions(null));
		context.add(RenderContext.class, new RenderContext(new ShortCodes(Map.of(), tagparser), DefaultTheme.NO_THEME));

		context.add(SiteMediaServiceFeature.class, new SiteMediaServiceFeature(new FileMediaService(null)));
		context.add(InjectorFeature.class, new InjectorFeature(Mockito.mock(Injector.class)));
		context.add(HookSystemFeature.class, new HookSystemFeature(new CMSHookSystem()));
		
		context.add(ContentNodeMapperFeature.class, new ContentNodeMapperFeature(contentMapper));
		context.add(ContentFormatRendererRegistryFeature.class, new ContentFormatRendererRegistryFeature(registry));
		context.add(ContentParserFeature.class, new ContentParserFeature(contentParser));
		
		final SiteProperties siteProperties = new TestSiteProperties(Map.of(
				"context_path", "/"
		));
		context.add(SitePropertiesFeature.class, new SitePropertiesFeature(siteProperties));
		
		Configuration config = Mockito.mock(Configuration.class);
		SiteConfiguration siteConfig = Mockito.mock(SiteConfiguration.class);
		Mockito.when(siteConfig.siteProperties()).thenReturn(siteProperties);
		Mockito.when(config.get(SiteConfiguration.class)).thenReturn(siteConfig);
		context.add(ConfigurationFeature.class, new ConfigurationFeature(config));
		
		context.add(
				ServerPropertiesFeature.class, 
				new ServerPropertiesFeature(new ExtendedServerProperties(ConfigurationFactory.serverConfiguration()))
		);
		
		context.add(TemplateHooks.class, new TemplateHooks(context));
		context.add(DBHooks.class, new DBHooks(context));

		return context;
	}
}
