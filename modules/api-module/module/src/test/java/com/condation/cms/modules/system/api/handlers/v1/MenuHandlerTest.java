package com.condation.cms.modules.system.api.handlers.v1;

/*-
 * #%L
 * CMS Api Module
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;

class MenuHandlerTest {

	@Test
	void rejectsMalformedOrNonInternalCurrentPaths() {
		assertThatThrownBy(() -> MenuHandler.currentParameter("current=%ZZ"))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> MenuHandler.currentParameter("current=https%3A%2F%2Fexample.com"))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> MenuHandler.currentParameter("current=%2Fone&current=%2Ftwo"))
				.isInstanceOf(IllegalArgumentException.class);
		assertThat(MenuHandler.currentParameter("current=%2Fabout"))
				.isEqualTo("/about");
	}
}
