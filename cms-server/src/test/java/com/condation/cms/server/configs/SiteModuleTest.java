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
import com.condation.cms.api.configuration.Configuration;
import com.condation.cms.api.configuration.configs.SiteConfiguration;
import com.condation.cms.api.eventbus.events.ReloadSiteConfig;
import com.condation.cms.core.configuration.ConfigManagement;
import com.condation.cms.core.injector.DefaultInjector;
import com.condation.elements.events.api.EventBus;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import org.quartz.Scheduler;
import org.quartz.Trigger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class SiteModuleTest {

	@Test
	@ResourceLock(Resources.SYSTEM_PROPERTIES)
	void sitePropertiesShareTheEffectiveConfigurationAndReloads(@TempDir Path siteBase) throws Exception {
		var environmentOverride = System.getenv("CMS_ENV");
		var propertyEnvironment = "prod".equals(environmentOverride) ? "dev" : "prod";
		var previousEnvironment = System.setProperty("cms.env", propertyEnvironment);
		try {
			var environment = environmentOverride == null ? propertyEnvironment : environmentOverride;
			Files.writeString(siteBase.resolve("site.toml"), "baseurl = '/base-toml'");
			Files.writeString(siteBase.resolve("site.yaml"), "id: demo\nbaseurl: /base-yaml\n");
			var overlayYaml = siteBase.resolve("site-%s.yaml".formatted(environment));
			var overlayToml = siteBase.resolve("site-%s.toml".formatted(environment));
			Files.writeString(overlayYaml, "id: overlay-id\nbaseurl: /env-yaml\n");

			var scheduler = mock(Scheduler.class);
			var configuration = new Configuration();
			var injector = DefaultInjector.create(new SiteGlobalModule(), new SiteModule("demo", siteBase, configuration),
					bindings -> bindings.register(Scheduler.class, _ -> scheduler));
			var properties = injector.getInstance(SiteProperties.class);
			injector.getInstance(ConfigManagement.class).initConfiguration(configuration);
			var configuredProperties = configuration.get(SiteConfiguration.class).siteProperties();

			assertThat(properties.id()).isEqualTo("demo");
			assertThat(configuredProperties.id()).isEqualTo("demo");
			assertThat(properties.baseUrl()).isEqualTo("/env-yaml");
			assertThat(configuredProperties.baseUrl()).isEqualTo("/env-yaml");
			verify(scheduler).scheduleJob(argThat(job -> job.getKey().getName().equals("demo-site")), any(Trigger.class));

			var eventBus = injector.getInstance(EventBus.class);
			Files.writeString(overlayToml, "baseurl = '/env-toml'");
			eventBus.syncPublish(new ReloadSiteConfig());
			assertThat(properties.baseUrl()).isEqualTo("/env-toml");
			assertThat(configuredProperties.baseUrl()).isEqualTo("/env-toml");

			Files.delete(overlayToml);
			Files.delete(overlayYaml);
			eventBus.syncPublish(new ReloadSiteConfig());
			assertThat(properties.baseUrl()).isEqualTo("/base-yaml");
			assertThat(configuredProperties.baseUrl()).isEqualTo("/base-yaml");
		} finally {
			if (previousEnvironment == null) {
				System.clearProperty("cms.env");
			} else {
				System.setProperty("cms.env", previousEnvironment);
			}
		}
	}
}
