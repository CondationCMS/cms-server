package com.condation.cms.cli.commands.modules;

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

import com.condation.cms.api.utils.ServerUtil;
import com.condation.cms.cli.CLICommand;
import com.condation.cms.extensions.repository.ModuleInfo;
import com.condation.cms.extensions.repository.RemoteModuleRepository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GetAllCommandTest {

	@Test
	void installsMissingModulesFromActiveProfilesOnly(@TempDir Path home) throws IOException {
		Files.writeString(home.resolve("server.toml"), "profiles = ['authoring']");
		var site = Files.createDirectories(home.resolve("hosts/demo"));
		Files.writeString(site.resolve("site.yaml"), "modules: {active: [installed-module]}");
		var authoring = Files.createDirectories(site.resolve("profiles/authoring"));
		Files.writeString(authoring.resolve("site.yaml"), "modules: {active: [ui-module]}");
		var delivery = Files.createDirectories(site.resolve("profiles/delivery"));
		Files.writeString(delivery.resolve("site.yaml"), "modules: {active: [delivery-module]}");
		var modules = home.resolve("modules");
		Files.createDirectories(modules.resolve("installed-module"));

		try (var serverUtil = mockStatic(ServerUtil.class, CALLS_REAL_METHODS);
				var repositories = mockConstruction(RemoteModuleRepository.class)) {
			serverUtil.when(ServerUtil::getHome).thenReturn(home);
			var cli = new CommandLine(new CLICommand());
			var getAll = (GetAllCommand) cli.getSubcommands().get("module").getSubcommands().get("get-all").getCommand();
			var repository = getAll.getRepository();
			assertThat(repositories.constructed()).contains(repository);
			var moduleInfo = new ModuleInfo();
			moduleInfo.setCompatibility("*");
			moduleInfo.setFile("ui-module.zip");
			moduleInfo.setSignature("fixture-signature");
			when(repository.exists("ui-module")).thenReturn(true);
			when(repository.getInfo("ui-module")).thenReturn(Optional.of(moduleInfo));
			doAnswer(_ -> {
				Files.createDirectory(modules.resolve("ui-module"));
				return null;
			}).when(repository).download(moduleInfo.getFile(), moduleInfo.getSignature(), modules);

			assertThat(cli.execute("module", "get-all")).isZero();
			assertThat(modules.resolve("ui-module")).isDirectory();
			assertThat(cli.execute("module", "get-all")).isZero();

			verify(repository).exists("ui-module");
			verify(repository).download("ui-module.zip", "fixture-signature", modules);
			verify(repository, never()).exists("installed-module");
			verify(repository, never()).exists("delivery-module");
		}
	}
}
