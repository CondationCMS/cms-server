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

import com.condation.cms.api.exceptions.IllegalConfigurationException;
import com.condation.cms.core.configuration.configs.SimpleConfiguration;
import com.condation.cms.core.configuration.properties.ExtendedServerProperties;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public record SiteConfigurationContext(String environment, List<String> profiles) {

	private static final Pattern PROFILE_NAME = Pattern.compile("[a-zA-Z0-9][a-zA-Z0-9._-]*");

	public SiteConfigurationContext {
		profiles = List.copyOf(profiles);
		var names = new HashSet<String>();
		for (var profile : profiles) {
			if (!PROFILE_NAME.matcher(profile).matches() || profile.endsWith(".")) {
				throw new IllegalConfigurationException("Invalid profile name: " + profile);
			}
			if (!names.add(profile.toLowerCase(Locale.ROOT))) {
				throw new IllegalConfigurationException("Duplicate active profile: " + profile);
			}
		}
	}

	public static SiteConfigurationContext from(SimpleConfiguration server) {
		var profiles = new ArrayList<String>();
		for (var source : server.getSources()) {
			var value = source.get("profiles");
			if (value == null) {
				continue;
			}
			if (!(value instanceof List<?> list)) {
				throw new IllegalConfigurationException("Server setting 'profiles' must be a list of profile names");
			}
			for (var item : list) {
				if (!(item instanceof String name)) {
					throw new IllegalConfigurationException("Server setting 'profiles' must contain only profile names");
				}
				profiles.add(name);
			}
		}
		return new SiteConfigurationContext(new ExtendedServerProperties(server).env(), profiles);
	}
}
