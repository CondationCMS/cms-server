package com.condation.cms.core.configuration;

/*-
 * #%L
 * CMS Core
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

import com.condation.cms.api.Constants;
import com.condation.cms.core.configuration.configs.SimpleConfiguration;
import com.condation.cms.api.eventbus.events.ReloadMediaConfig;
import com.condation.cms.api.eventbus.events.ReloadCollectionsConfig;
import com.condation.cms.api.eventbus.events.ReloadParentThemeConfig;
import com.condation.cms.api.eventbus.events.ReloadServerConfig;
import com.condation.cms.api.eventbus.events.ReloadSiteConfig;
import com.condation.cms.api.eventbus.events.ReloadTaxonomyConfig;
import com.condation.cms.api.eventbus.events.ReloadThemeConfig;
import com.condation.cms.api.scheduler.CronJobScheduler;
import com.condation.cms.api.utils.ServerUtil;
import com.condation.cms.core.configuration.configs.MediaConfiguration;
import com.condation.cms.core.configuration.configs.TaxonomyConfiguration;
import com.condation.cms.core.configuration.reload.CompositeReload;
import com.condation.cms.core.configuration.reload.CronReload;
import com.condation.cms.core.configuration.reload.EventReload;
import com.condation.cms.core.configuration.reload.NoReload;
import com.condation.cms.core.configuration.source.FileConfigSource;
import com.condation.cms.core.configuration.source.LayeredConfigSource;
import com.condation.cms.core.configuration.source.TomlConfigSource;
import com.condation.cms.core.configuration.source.YamlConfigSource;
import com.condation.elements.events.api.EventBus;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;

/**
 *
 * @author t.marx
 */
@Slf4j
public class ConfigurationFactory {
	private static final String CONFIG_RELOAD_CRON = "0/10 * * * * ?";
	private static final Path SITE_CONFIG_NAME = Path.of("site");

	public static ConfigManagement create(Path hostBase, EventBus eventBus, CronJobScheduler cronScheduler) throws IOException {
		return create(hostBase, null, eventBus, cronScheduler);
	}

	public static ConfigManagement create(Path hostBase, String siteId, EventBus eventBus, CronJobScheduler cronScheduler) throws IOException {
		return create(hostBase, siteId, eventBus, cronScheduler, null);
	}

	public static ConfigManagement create(Path hostBase, String siteId, EventBus eventBus, CronJobScheduler cronScheduler,
			SiteConfigurationContext startupContext) throws IOException {
		ConfigManagement management = new ConfigManagement(siteId);

		final SimpleConfiguration serverConfiguration = serverConfiguration(eventBus);
		var context = startupContext == null ? SiteConfigurationContext.from(serverConfiguration) : startupContext;
		final SimpleConfiguration siteConfiguration = siteConfiguration(
				eventBus,
				context,
				hostBase,
				new CompositeReload(
					new CronReload(CONFIG_RELOAD_CRON, cronScheduler),
						new EventReload<>(eventBus, ReloadSiteConfig.class)
				)
		);
		final TaxonomyConfiguration taxonomyConfiguration = taxonomyConfiguration(
				eventBus, 
				hostBase,
				new CompositeReload(
					new CronReload(CONFIG_RELOAD_CRON, cronScheduler),
						new EventReload<>(eventBus, ReloadTaxonomyConfig.class)
				)
		);
		final com.condation.cms.core.configuration.configs.CollectionConfiguration collectionConfiguration = collectionConfiguration(
				eventBus,
				hostBase,
				new CompositeReload(
					new CronReload(CONFIG_RELOAD_CRON, cronScheduler),
						new EventReload<>(eventBus, ReloadCollectionsConfig.class)
				)
		);

		final SimpleConfiguration themeConfiguration = themeConfiguration(
				"theme", 
				eventBus, 
				siteConfiguration.getString("theme", "null")
		);
		final SimpleConfiguration parentThemeConfiguration = themeConfiguration(
				"parent-theme", 
				eventBus, 
				themeConfiguration.getString("parent", "null")
		);
		
		final MediaConfiguration mediaConfiguration = mediaConfiguration(
				eventBus, 
				hostBase,
				List.of(
						siteConfiguration.getString("theme", "null"),
						themeConfiguration.getString("parent", "null")
				)
		);
		
		management.add(serverConfiguration.id(), serverConfiguration);
		management.add(siteConfiguration.id(), siteConfiguration);
		management.add(taxonomyConfiguration.id(), taxonomyConfiguration);
		management.add(collectionConfiguration.id(), collectionConfiguration);
		management.add(mediaConfiguration.id(), mediaConfiguration);
		management.add(themeConfiguration.id(), themeConfiguration);
		management.add(themeConfiguration.id(), parentThemeConfiguration);
		
		return management;
	}

	public static SimpleConfiguration themeConfiguration(String id, String themePath) throws IOException {
		return themeConfiguration(id, null, themePath);
	}
	private static SimpleConfiguration themeConfiguration(String id, EventBus eventBus, String theme) throws IOException {
		var themeBase = ServerUtil.getPath(Constants.Folders.THEMES);
		ReloadStrategy reloadStrategy;
		if ("parent-theme".equals(id)) {
			reloadStrategy = new EventReload<>(eventBus, ReloadParentThemeConfig.class);
		} else {
			reloadStrategy = new EventReload<>(eventBus, ReloadThemeConfig.class);
		}
		return SimpleConfiguration.builder(eventBus)
				.id(id)
				.reloadStrategy(reloadStrategy)
				.addSource(YamlConfigSource.build(themeBase.resolve("%s/theme.yaml".formatted(theme))))
				.addSource(TomlConfigSource.build(themeBase.resolve("%s/theme.toml".formatted(theme))))
				.build();
	}

	public static SimpleConfiguration serverConfiguration() throws IOException {
		return serverConfiguration(null);
	}

	public static SiteConfigurationContext siteConfigurationContext() throws IOException {
		return SiteConfigurationContext.from(serverConfiguration());
	}
	private static SimpleConfiguration serverConfiguration(EventBus eventBus) throws IOException {
		return SimpleConfiguration.builder(eventBus)
				.id("server")
				.reloadStrategy(new EventReload<>(eventBus, ReloadServerConfig.class))
				.addSource(TomlConfigSource.build(ServerUtil.getPath("server.toml")))
				.addSource(YamlConfigSource.build(ServerUtil.getPath("server.yaml")))
				.build();
	}

	private static MediaConfiguration mediaConfiguration(EventBus eventBus, Path hostBase, List<String> themes) throws IOException {
		var themeBase = ServerUtil.getPath(Constants.Folders.THEMES);
		List<ConfigSource> themeSources = new ArrayList<>();
		for (String theme : themes) {
			themeSources.add(
					YamlConfigSource.build(themeBase.resolve("%s/config/media.yaml".formatted(theme))));
			themeSources.add(
					TomlConfigSource.build(themeBase.resolve("%s/config/media.toml".formatted(theme))));
		};
		
		themeSources.add(YamlConfigSource.build(hostBase.resolve("config/media.yaml")));
		themeSources.add(TomlConfigSource.build(hostBase.resolve("config/media.toml")));
		
		return MediaConfiguration.builder(eventBus)
				.id("media")
				.reloadStrategy(new EventReload<>(eventBus, ReloadMediaConfig.class))
				.addAllSources(themeSources)
				.build();
	}

	public static SimpleConfiguration siteConfiguration(String env, Path hostBase) throws IOException {
		return siteConfiguration(null, env, hostBase, new NoReload());
	}

	public static SimpleConfiguration siteConfiguration(Path hostBase, SiteConfigurationContext context) throws IOException {
		return siteConfiguration(null, context, hostBase, new NoReload());
	}

	public static SimpleConfiguration baseSiteConfiguration(Path siteBase) throws IOException {
		var builder = SimpleConfiguration.builder().id("site");
		for (var path : ConfigSourceResolver.formats(siteBase.resolve(SITE_CONFIG_NAME))) {
			builder.addSource(FileConfigSource.open(path));
		}
		return builder.build();
	}

	public static SimpleConfiguration siteConfiguration(EventBus eventBus, String env, Path siteBase, ReloadStrategy reloadStrategy) throws IOException {
		return siteConfiguration(eventBus, new SiteConfigurationContext(env, List.of()), siteBase, reloadStrategy);
	}

	private static SimpleConfiguration siteConfiguration(EventBus eventBus, SiteConfigurationContext context, Path siteBase,
			ReloadStrategy reloadStrategy) throws IOException {
		var files = new ArrayList<FileConfigSource>();
		for (var path : ConfigSourceResolver.resolve(siteBase, context, SITE_CONFIG_NAME)) {
			files.add(FileConfigSource.open(path));
		}
		log.info("Site configuration for {} in source order: {}", siteBase,
				files.stream().filter(FileConfigSource::exists).map(FileConfigSource::path).toList());
		var builder = SimpleConfiguration.builder(eventBus).id("site").reloadStrategy(reloadStrategy);
		if (context.profiles().isEmpty()) {
			files.forEach(builder::addSource);
		} else {
			builder.addSource(new LayeredConfigSource(files));
		}
		return builder.build();
	}

	private static TaxonomyConfiguration taxonomyConfiguration(EventBus eventBus, Path hostBase, ReloadStrategy reloadStrategy) throws IOException {

		return TaxonomyConfiguration.builder(eventBus)
				.id("taxonomy")
				.reloadStrategy(reloadStrategy)
				.hostBase(hostBase)
				.addSource(YamlConfigSource.build(hostBase.resolve("config/taxonomy.yaml")))
				.addSource(TomlConfigSource.build(hostBase.resolve("config/taxonomy.toml")))
				.build();
	}

	private static com.condation.cms.core.configuration.configs.CollectionConfiguration collectionConfiguration(
			EventBus eventBus,
			Path hostBase,
			ReloadStrategy reloadStrategy) throws IOException {
		return com.condation.cms.core.configuration.configs.CollectionConfiguration.builder(eventBus)
				.id("collections")
				.reloadStrategy(reloadStrategy)
				.addSource(YamlConfigSource.build(hostBase.resolve("config/collections.yaml")))
				.addSource(TomlConfigSource.build(hostBase.resolve("config/collections.toml")))
				.build();
	}
}
