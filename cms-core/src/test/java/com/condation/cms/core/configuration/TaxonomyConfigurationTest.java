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

import com.condation.cms.core.configuration.configs.TaxonomyConfiguration;
import com.condation.cms.core.configuration.source.TomlConfigSource;
import com.condation.cms.core.configuration.source.YamlConfigSource;
import com.condation.elements.events.api.EventBus;
import java.io.IOException;
import java.nio.file.Path;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.quartz.SchedulerException;

/**
 *
 * @author t.marx
 */
@ExtendWith(MockitoExtension.class)
public class TaxonomyConfigurationTest {
	
	TaxonomyConfiguration configuration;
	
	@Mock
	EventBus eventBus;
	
	@BeforeEach
	public void setup() throws IOException, SchedulerException {
		configuration = TaxonomyConfiguration.builder(eventBus)
				.id("taxonomy-config")
				.hostBase(Path.of("."))
				.addSource(YamlConfigSource.build(Path.of("config/taxonomy.yaml")))
				.addSource(TomlConfigSource.build(Path.of("config/taxonomy.toml")))
				.build();
	}

	@Test
	public void testSomeMethod() {
		var taxonomies = configuration.getTaxonomies();
		
		Assertions.assertThat(taxonomies)
				.hasSize(2)
				.containsKey("tags");
		Assertions.assertThat(taxonomies.get("tags").getValues()).hasSize(3);
	}
	
}
