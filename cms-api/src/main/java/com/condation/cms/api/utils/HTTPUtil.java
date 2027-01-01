package com.condation.cms.api.utils;

/*-
 * #%L
 * CMS Api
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
import com.condation.cms.api.feature.features.IsPreviewFeature;
import com.condation.cms.api.feature.features.SitePropertiesFeature;
import com.google.common.base.Strings;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 *
 * @author t.marx
 */
public class HTTPUtil {

	public static String appendPreviewParameter(String url, final FeatureContainer featureContainer) {

		// is external url
		if (url.startsWith("http") || url.startsWith("https")) {
			return url;
		}

		String fragment = "";
		int fragmentIndex = url.indexOf('#');
		if (fragmentIndex >= 0) {
			fragment = url.substring(fragmentIndex);
			url = url.substring(0, fragmentIndex);
		}

		if (featureContainer.has(IsPreviewFeature.class)) {
			var feature = featureContainer.get(IsPreviewFeature.class);
			if (url.contains("?")) {
				url += "&preview=" + feature.mode().getValue();
			} else {
				url += "?preview=" + feature.mode().getValue();
			}
		}

		return url + fragment;
	}

	public static String previewCookieName(SiteProperties site) {
		String path = site.contextPath();
		if ("/".equals(path) || path.isEmpty()) return "cms-preview-token";
		return "cms-preview-token-" + java.util.Base64.getUrlEncoder().withoutPadding()
				.encodeToString(path.getBytes(java.nio.charset.StandardCharsets.UTF_8));
	}

	/**
	 * Adds the context according to the siteproperties and the preview to an
	 * url
	 *
	 * @param url
	 * @param featureContainer
	 * @return
	 */
	public static String modifyUrl(String url, final FeatureContainer featureContainer) {

		// Externe URL
		if (url.startsWith("http://") || url.startsWith("https://")) {
			return url;
		}

		// Fragment (#...) abtrennen
		String fragment = "";
		int fragmentIndex = url.indexOf('#');
		if (fragmentIndex >= 0) {
			fragment = url.substring(fragmentIndex);
			url = url.substring(0, fragmentIndex);
		}

		url = prependContext(
				url,
				featureContainer.get(SitePropertiesFeature.class).siteProperties()
		);

		if (featureContainer.has(IsPreviewFeature.class)
				&& !hasQueryParameter(url, "preview")) {

			var feature = featureContainer.get(IsPreviewFeature.class);

			url += url.contains("?")
					? "&preview=" + feature.mode().getValue()
					: "?preview=" + feature.mode().getValue();
		}

		return url + fragment;
	}

	private static boolean hasQueryParameter(String url, String parameterName) {
		int queryStart = url.indexOf('?');

		if (queryStart < 0) {
			return false;
		}

		String query = url.substring(queryStart + 1);

		for (String parameter : query.split("&")) {
			int equalsIndex = parameter.indexOf('=');
			String name = equalsIndex >= 0
					? parameter.substring(0, equalsIndex)
					: parameter;

			if (parameterName.equals(name)) {
				return true;
			}
		}

		return false;
	}

	/**
	 * Adds the context according to the siteproperties to an url
	 *
	 * @param url
	 * @param siteProperties
	 * @return
	 */
	public static String prependContext(String url, final SiteProperties siteProperties) {

		// is external url
		if (url.startsWith("http") || url.startsWith("https")) {
			return url;
		}
		if (url.startsWith("../")) {
			return url;
		}

		var contextPath = siteProperties.contextPath();
		if (!"/".equals(contextPath)) {
			url = contextPath + url;
		}

		if (!url.startsWith("/")) {
			url = "/" + url;
		}

		return url;
	}

	public static Map<String, List<String>> queryParameters(String query) {
		if (Strings.isNullOrEmpty(query)) {
			return Collections.emptyMap();
		}
		return Pattern.compile("&")
				.splitAsStream(query)
				.map(s -> Arrays.copyOf(s.split("=", 2), 2))
				.collect(Collectors.groupingBy(s -> decode(s[0]), Collectors.mapping(s -> decode(s[1]), Collectors.toList())));
	}

	private static String decode(final String encoded) {
		return Optional.ofNullable(encoded)
				.map(e -> URLDecoder.decode(e, StandardCharsets.UTF_8))
				.orElse(null);
	}
}
