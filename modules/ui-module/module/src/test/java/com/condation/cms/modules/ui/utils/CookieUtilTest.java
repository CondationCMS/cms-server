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
import com.condation.cms.api.feature.features.IsDevModeFeature;
import com.condation.cms.api.feature.features.SitePropertiesFeature;
import com.condation.cms.api.request.RequestContext;
import org.eclipse.jetty.http.HttpCookie;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class CookieUtilTest {
	@Test
	void scopedSessionAndRemoval() {
		var context = new RequestContext();
		var site = mock(SiteProperties.class);
		when(site.contextPath()).thenReturn("/de");
		context.add(SitePropertiesFeature.class, new SitePropertiesFeature(site));
		for (String name : new String[]{CookieUtil.MANAGER, CookieUtil.LOGIN}) {
			var cookie = CookieUtil.cookie(name, "value", context);
			assertThat(cookie.isSecure()).isTrue();
			assertThat(cookie.isHttpOnly()).isTrue();
			assertThat(cookie.getDomain()).isNull();
			assertThat(cookie.getSameSite()).isEqualTo(HttpCookie.SameSite.STRICT);
			assertThat(cookie.getPath()).isEqualTo("/de/manager");
			assertThat(cookie.getMaxAge()).isNegative();
			assertThat(cookie.getExpires()).isNull();
			var deletion = CookieUtil.cookie(name, null, context);
			assertThat(deletion.getPath()).isEqualTo(cookie.getPath());
			assertThat(deletion.getMaxAge()).isZero();
		}
		var preview = CookieUtil.cookie(CookieUtil.PREVIEW, "token", context);
		assertThat(preview.getPath()).isEqualTo("/de");
		assertThat(preview.getMaxAge()).isEqualTo(3600);
		assertThat(CookieUtil.cookie(CookieUtil.PREVIEW, null, context).getName()).isEqualTo(preview.getName());
		when(site.contextPath()).thenReturn("/fr");
		assertThat(CookieUtil.cookie(CookieUtil.PREVIEW, "token", context).getName()).isNotEqualTo(preview.getName());
		context.add(IsDevModeFeature.class, new IsDevModeFeature());
		when(site.contextPath()).thenReturn("/");
		var local = CookieUtil.cookie(CookieUtil.MANAGER, "value", context);
		assertThat(local.isSecure()).isFalse();
		assertThat(local.getPath()).isEqualTo("/manager");
		assertThat(CookieUtil.cookie(CookieUtil.PREVIEW, null, context).getPath()).isEqualTo("/");
	}
}
