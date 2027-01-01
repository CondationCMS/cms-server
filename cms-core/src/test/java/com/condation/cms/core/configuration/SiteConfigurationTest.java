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

import com.condation.cms.api.eventbus.EventBus;
import com.condation.cms.api.eventbus.events.ConfigurationReloadEvent;
import com.condation.cms.api.exceptions.IllegalConfigurationException;
import com.condation.cms.api.scheduler.CronJobScheduler;
import com.condation.cms.api.utils.ServerUtil;
import com.condation.cms.core.configuration.configs.SimpleConfiguration;
import com.condation.cms.core.configuration.properties.ExtendedSiteProperties;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.List;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.junit.jupiter.MockitoExtension;
import org.quartz.SchedulerException;
import org.yaml.snakeyaml.error.YAMLException;

import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;

/**
 *
 * @author t.marx
 */
@ExtendWith(MockitoExtension.class)
public class SiteConfigurationTest {

	private SimpleConfiguration siteConfig;
	private ExtendedSiteProperties siteProperties;
	
	@BeforeEach
	public void setup() throws IOException, SchedulerException {
		siteConfig = ConfigurationFactory.siteConfiguration("dev", Path.of("config"));
		
		siteProperties = new ExtendedSiteProperties(siteConfig);
	}
	
	@AfterEach
	public void shutdown () throws SchedulerException {
	}

	@Test
	void contentRendererSelectionsMergeAcrossProfiles(@TempDir Path site) throws IOException {
		Files.writeString(site.resolve("site.toml"), "[content.renderers]\nmarkdown = 'system'\nhtml = 'plain'\n");
		Files.writeString(site.resolve("site-prod.yaml"), "content:\n  renderers:\n    markdown: custom\n");
		var properties = new ExtendedSiteProperties(ConfigurationFactory.siteConfiguration("prod", site));
		Assertions.assertThat(properties.contentRenderers()).containsEntry("markdown", "custom").containsEntry("html", "plain");
	}

	@Test
	void fixedContentProcessingDefaultsAndProfileSwitches(@TempDir Path site) throws IOException {
		Files.writeString(site.resolve("site.toml"), "id = 'example'\n");
		var properties = new ExtendedSiteProperties(ConfigurationFactory.siteConfiguration("prod", site));
		Assertions.assertThat(properties.contentTemplateEnabled()).isFalse();
		Assertions.assertThat(properties.contentShortcodesEnabled()).isTrue();

		Files.writeString(site.resolve("site.toml"), "[content]\nshortcodes = false\n");
		Files.writeString(site.resolve("site-prod.yaml"), "content:\n  template: true\n");
		properties = new ExtendedSiteProperties(ConfigurationFactory.siteConfiguration("prod", site));
		Assertions.assertThat(properties.contentTemplateEnabled()).isTrue();
		Assertions.assertThat(properties.contentShortcodesEnabled()).isFalse();
	}

	@Test
	void contentSwitchesFollowProfileReload(@TempDir Path site) throws IOException {
		Files.writeString(site.resolve("site.toml"), "[content]\nshortcodes = false\n");
		var config = ConfigurationFactory.siteConfiguration("prod", site);
		var properties = new ExtendedSiteProperties(config);
		Assertions.assertThat(properties.contentTemplateEnabled()).isFalse();
		Files.writeString(site.resolve("site-prod.yaml"), "content:\n  template: true\n");
		config.reload();
		Assertions.assertThat(properties.contentTemplateEnabled()).isTrue();
		Assertions.assertThat(properties.contentShortcodesEnabled()).isFalse();
	}

	@Test
	void invalidContentSwitchIdentifiesTheKeyAndSite(@TempDir Path site) throws IOException {
		Files.writeString(site.resolve("site.toml"), "id = 'sample'\n[content]\ntemplate = 'false'\n");
		var properties = new ExtendedSiteProperties(ConfigurationFactory.siteConfiguration("prod", site));
		Assertions.assertThatThrownBy(properties::contentTemplateEnabled).isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("content.template").hasMessageContaining("sample");
	}

	@Test
	void invalidProfileSwitchDoesNotFallBackToBaseValue(@TempDir Path site) throws IOException {
		Files.writeString(site.resolve("site.toml"), "id = 'sample'\n[content]\nshortcodes = false\n");
		Files.writeString(site.resolve("site-prod.yaml"), "content:\n  shortcodes: 'true'\n");
		var properties = new ExtendedSiteProperties(ConfigurationFactory.siteConfiguration("prod", site));
		Assertions.assertThatThrownBy(properties::contentShortcodesEnabled).isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("content.shortcodes").hasMessageContaining("sample");
	}

	@Test
	public void test_hostname() {
		var hostnames = siteProperties.hostnames();
		
		Assertions.assertThat(hostnames).contains("localhost", "condation.com");
	}

	@Test
	void retriesAnInvalidOverlayWithoutLosingTheLastValidData(@TempDir Path siteBase) throws IOException {
		var overlay = siteBase.resolve("site-prod.yaml");
		Files.writeString(overlay, "theme: current");
		var configuration = ConfigurationFactory.siteConfiguration("prod", siteBase);

		var updatedTime = FileTime.from(Instant.now().plusSeconds(10));
		Files.writeString(overlay, "theme: [");
		Files.setLastModifiedTime(overlay, updatedTime);
		Assertions.assertThatThrownBy(configuration::reload).isInstanceOf(YAMLException.class);
		Assertions.assertThat(configuration.getString("theme")).isEqualTo("current");

		Files.writeString(overlay, "theme: updated");
		Files.setLastModifiedTime(overlay, updatedTime);
		configuration.reload();
		Assertions.assertThat(configuration.getString("theme")).isEqualTo("updated");
	}

	@Test
	void mergesServerSelectedProfilesAfterTheEnvironment(@TempDir Path home) throws IOException {
		Files.writeString(home.resolve("server.toml"), "profiles = ['delivery']");
		Files.writeString(home.resolve("server.yaml"), "profiles: [authoring]");
		var host = Files.createDirectory(home.resolve("demo"));
		var delivery = Files.createDirectories(host.resolve("profiles/delivery"));
		var authoring = Files.createDirectories(host.resolve("profiles/authoring"));
		var environment = System.getenv().getOrDefault("CMS_ENV", System.getProperty("cms.env", "prod"));
		Files.writeString(host.resolve("site.yaml"), """
				hostname: base.example
				baseurl: /base
				options:
				  paths: [one]
				  region: europe
				ui:
				  label: Base
				""");
		Files.writeString(host.resolve("site-%s.toml".formatted(environment)), "baseurl = '/env'");
		Files.writeString(delivery.resolve("site.yaml"), "options: {paths: [one], delivery: true}\nbaseurl: /delivery");
		Files.writeString(authoring.resolve("site.toml"), "baseurl = '/authoring-toml'");
		Files.writeString(authoring.resolve("site.yaml"), """
				baseurl: /authoring-yaml
				hostname: [author.example]
				options: {paths: [two]}
				ui: false
				""");

		try (var serverUtil = mockStatic(ServerUtil.class, CALLS_REAL_METHODS)) {
			serverUtil.when(ServerUtil::getHome).thenReturn(home);
			var manager = ConfigurationFactory.create(host, "demo", mock(EventBus.class), mock(CronJobScheduler.class));
			var config = manager.<SimpleConfiguration>get("site").orElseThrow();
			Assertions.assertThat(manager.siteProperties().baseUrl()).isEqualTo("/authoring-yaml");
			Assertions.assertThat(manager.siteProperties().hostnames()).containsExactly("author.example");
			Assertions.assertThat(config.getMap("options")).containsEntry("region", "europe")
					.containsEntry("delivery", true).containsEntry("paths", List.of("one", "one", "two"));
			Assertions.assertThat(config.getList("options.paths")).containsExactly("one", "one", "two");
			Assertions.assertThat(config.get("ui.label")).isNull();

			var otherSite = Files.createDirectory(home.resolve("other"));
			Files.writeString(otherSite.resolve("site.yaml"), "baseurl: /other");
			var other = ConfigurationFactory.create(otherSite, "other", mock(EventBus.class), mock(CronJobScheduler.class));
			Assertions.assertThat(other.siteProperties().baseUrl()).isEqualTo("/other");
		}
	}

	@Test
	void reloadsProfileFilesWithTheStartupSelectionAndKeepsLastValidValues(@TempDir Path home) throws IOException {
		var server = home.resolve("server.toml");
		Files.writeString(server, "profiles = ['authoring']");
		var host = Files.createDirectory(home.resolve("demo"));
		var authoring = Files.createDirectories(host.resolve("profiles/authoring"));
		var overlay = authoring.resolve("site.yaml");
		var delivery = Files.createDirectories(host.resolve("profiles/delivery"));
		Files.writeString(delivery.resolve("site.yaml"), "baseurl: /delivery");
		Files.writeString(host.resolve("site.yaml"), "baseurl: /base");

		try (var serverUtil = mockStatic(ServerUtil.class, CALLS_REAL_METHODS)) {
			serverUtil.when(ServerUtil::getHome).thenReturn(home);
			var bus = mock(EventBus.class);
			var manager = ConfigurationFactory.create(host, "demo", bus, mock(CronJobScheduler.class));
			var config = manager.<SimpleConfiguration>get("site").orElseThrow();
			Assertions.assertThat(manager.siteProperties().baseUrl()).isEqualTo("/base");

			Files.writeString(overlay, "baseurl: /authoring");
			config.reload();
			Assertions.assertThat(manager.siteProperties().baseUrl()).isEqualTo("/authoring");
			verify(bus).publish(new ConfigurationReloadEvent("site"));

			var changeTime = FileTime.from(Instant.now().plusSeconds(10));
			Files.writeString(overlay, "baseurl: [");
			Files.setLastModifiedTime(overlay, changeTime);
			Files.writeString(server, "profiles = ['delivery']");
			manager.reload();
			Assertions.assertThat(manager.siteProperties().baseUrl()).isEqualTo("/authoring");

			Files.writeString(overlay, "baseurl: /fixed");
			Files.setLastModifiedTime(overlay, changeTime);
			config.reload();
			Assertions.assertThat(manager.siteProperties().baseUrl()).isEqualTo("/fixed");

			Files.delete(overlay);
			config.reload();
			Assertions.assertThat(manager.siteProperties().baseUrl()).isEqualTo("/base");
			var restarted = ConfigurationFactory.create(host, "demo", mock(EventBus.class), mock(CronJobScheduler.class));
			Assertions.assertThat(restarted.siteProperties().baseUrl()).isEqualTo("/delivery");
		}
	}

	@ParameterizedTest
	@ValueSource(strings = {"authoring", "[42]", "['../authoring']", "[authoring, Authoring]"})
	void rejectsInvalidServerProfileLists(String profiles, @TempDir Path home) throws IOException {
		Files.writeString(home.resolve("server.yaml"), "profiles: " + profiles);
		try (var serverUtil = mockStatic(ServerUtil.class, CALLS_REAL_METHODS)) {
			serverUtil.when(ServerUtil::getHome).thenReturn(home);
			Assertions.assertThatThrownBy(ConfigurationFactory::siteConfigurationContext)
					.isInstanceOf(IllegalConfigurationException.class);
		}
	}
}
