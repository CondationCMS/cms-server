package com.condation.cms.modules.ui.utils;

/*-
 * #%L
 * UI Module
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
import com.condation.cms.api.feature.FeatureContainer;
import com.condation.cms.api.feature.features.InjectorFeature;
import com.condation.cms.core.configuration.ConfigManagement;
import com.condation.cms.core.configuration.configs.SimpleConfiguration;

public final class UISettings {

	private UISettings() {
	}

	public static String secret(FeatureContainer context) {
		return context.get(InjectorFeature.class).injector()
				.getInstance(ConfigManagement.class)
				.<SimpleConfiguration>get("server").orElseThrow()
				.getString("ui.secret");
	}

	public static boolean force2fa(SiteProperties site) {
		return site.getOrDefault("ui.force2fa", false);
	}
}
