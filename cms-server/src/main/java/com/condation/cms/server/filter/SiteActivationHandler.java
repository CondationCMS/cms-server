package com.condation.cms.server.filter;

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

import com.condation.cms.api.site.SiteActivationService;
import org.eclipse.jetty.http.HttpHeader;
import org.eclipse.jetty.http.HttpStatus;
import org.eclipse.jetty.server.Handler;
import org.eclipse.jetty.server.Request;
import org.eclipse.jetty.server.Response;
import org.eclipse.jetty.util.Callback;

public final class SiteActivationHandler extends Handler.Wrapper {

	private final String siteId;
	private final SiteActivationService activation;

	public SiteActivationHandler(Handler next, String siteId, SiteActivationService activation) {
		super(next);
		this.siteId = siteId;
		this.activation = activation;
	}

	@Override
	public boolean handle(Request request, Response response, Callback callback) throws Exception {
		if (activation.isEnabled(siteId)) {
			return super.handle(request, response, callback);
		}
		response.getHeaders().put(HttpHeader.CACHE_CONTROL, "no-store");
		response.setStatus(HttpStatus.SERVICE_UNAVAILABLE_503);
		callback.succeeded();
		return true;
	}
}
