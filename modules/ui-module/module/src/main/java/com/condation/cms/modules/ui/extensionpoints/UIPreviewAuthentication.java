package com.condation.cms.modules.ui.extensionpoints;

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

import com.condation.cms.api.configuration.configs.ServerConfiguration;
import com.condation.cms.api.extensions.PreviewAuthenticationExtensionPoint;
import com.condation.cms.api.feature.features.ConfigurationFeature;
import com.condation.cms.modules.ui.utils.TokenUtils;
import com.condation.modules.api.annotation.Extension;
import java.util.Optional;

@Extension(PreviewAuthenticationExtensionPoint.class)
public class UIPreviewAuthentication extends PreviewAuthenticationExtensionPoint {

	@Override
	public Optional<String> username(String token) {
		var secret = getContext().get(ConfigurationFeature.class).configuration()
				.get(ServerConfiguration.class).serverProperties().secret();
		return TokenUtils.getPayload(token, secret).map(TokenUtils.Payload::username);
	}
}
