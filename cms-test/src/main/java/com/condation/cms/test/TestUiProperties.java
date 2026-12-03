package com.condation.cms.test;

/*-
 * #%L
 * CMS Test Framework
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

import com.condation.cms.api.UIProperties;

/**
 *
 * @author thorstenmarx
 */
public class TestUiProperties implements UIProperties {

	private boolean force2Fa;

	public TestUiProperties() {
	}

	public TestUiProperties(boolean force2Fa) {
		this.force2Fa = force2Fa;
	}
	@Override
	public boolean force2fa() {
		return force2Fa;
	}

}
