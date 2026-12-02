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
import com.condation.cms.api.Constants;
import com.condation.cms.api.cache.CacheManager;
import com.condation.cms.api.cache.ICache;
import com.condation.cms.api.configuration.configs.SiteConfiguration;
import com.condation.cms.api.extensions.HttpRoutesExtensionPoint;
import com.condation.cms.api.extensions.Mapping;
import com.condation.cms.api.feature.features.CacheManagerFeature;
import com.condation.cms.api.feature.features.ConfigurationFeature;
import com.condation.cms.api.feature.features.DBFeature;
import com.condation.cms.api.feature.features.HookSystemFeature;
import com.condation.cms.api.feature.features.ModuleManagerFeature;
import com.condation.modules.api.annotation.Extension;
import com.condation.cms.modules.ui.http.HookHandler;
import com.condation.cms.modules.ui.http.JSActionHandler;
import com.condation.cms.modules.ui.http.RemoteCallHandler;
import com.condation.cms.modules.ui.http.ResourceHandler;
import com.condation.cms.modules.ui.http.UploadHandler;
import com.condation.cms.modules.ui.http.CompositeHttpHandler;
import com.condation.cms.modules.ui.http.PublicResourceHandler;
import com.condation.cms.modules.ui.http.auth.AjaxLoginHandler;
import com.condation.cms.modules.ui.http.auth.CSRFHandler;
import com.condation.cms.modules.ui.http.auth.LoginResourceHandler;
import com.condation.cms.modules.ui.http.auth.LogoutHandler;
import com.condation.cms.modules.ui.http.auth.RefreshTokenHandler;
import com.condation.cms.modules.ui.http.auth.UIAuthHandler;
import com.condation.cms.modules.ui.http.auth.UIAuthRedirectHandler;
import com.condation.cms.modules.ui.services.RemoteMethodService;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.FileSystem;
import java.nio.file.FileSystemAlreadyExistsException;
import java.nio.file.FileSystemNotFoundException;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.jetty.http.pathmap.PathSpec;

/**
 *
 * @author t.marx
 */
@Extension(HttpRoutesExtensionPoint.class)
@Slf4j
public class UIJettyHttpHandlerExtension extends HttpRoutesExtensionPoint {

	private static volatile Path managerResourceRoot;

	@Deprecated
	public static FileSystem createFileSystem(String base) {
		URL resource = UIJettyHttpHandlerExtension.class.getResource(base);
		if (resource == null) {
			throw new IllegalStateException("Resource '" + base + "' not found");
		}
		try {
			return resourcePath(resource.toURI()).getFileSystem();
		} catch (URISyntaxException | IOException ex) {
			throw new IllegalStateException("Could not resolve resource '" + base + "'", ex);
		}
	}

	private static Path getManagerResourceRoot() {
		if (managerResourceRoot == null) {
			synchronized (UIJettyHttpHandlerExtension.class) {
				if (managerResourceRoot == null) {
					URL resource = UIJettyHttpHandlerExtension.class.getResource("/manager");
					if (resource == null) {
						throw new IllegalStateException("Resource '/manager' not found");
					}
					try {
						managerResourceRoot = resourcePath(resource.toURI());
					} catch (URISyntaxException | IOException ex) {
						throw new IllegalStateException("Could not resolve manager resources", ex);
					}
				}
			}
		}
		return managerResourceRoot;
	}

	static Path resourcePath(URI uri) throws IOException {
		if ("file".equalsIgnoreCase(uri.getScheme())) {
			return Path.of(uri);
		}
		if (!"jar".equalsIgnoreCase(uri.getScheme())) {
			throw new IllegalArgumentException("Unsupported manager resource URI: " + uri);
		}

		int separator = uri.toString().indexOf("!/");
		if (separator < 0) {
			throw new IllegalArgumentException("Invalid manager resource URI: " + uri);
		}
		URI archiveUri = URI.create(uri.toString().substring(0, separator));
		try {
			FileSystems.getFileSystem(archiveUri);
		} catch (FileSystemNotFoundException ex) {
			try {
				FileSystems.newFileSystem(archiveUri, Map.of());
			} catch (FileSystemAlreadyExistsException ignored) {
				// Another caller opened the archive after the lookup.
			}
		}
		return Path.of(uri);
	}

	@Override
	public Mapping getMapping() {

		Mapping mapping = new Mapping();

		var siteProperties = getContext().get(ConfigurationFeature.class).configuration().get(SiteConfiguration.class).siteProperties();
		if (!siteProperties.ui().managerEnabled()) {
			return mapping;
		}

		var hookSystem = getRequestContext().get(HookSystemFeature.class).hookSystem();
		var moduleManager = getContext().get(ModuleManagerFeature.class).moduleManager();

		ICache<String, AtomicInteger> failedLoginsCounter = getContext().get(CacheManagerFeature.class).cacheManager().get("loginFails",
				new CacheManager.CacheConfig(10_000l, Duration.ofMinutes(1)),
				key -> new AtomicInteger(0)
		);

		ICache<String, AjaxLoginHandler.Login> logins = getContext().get(CacheManagerFeature.class).cacheManager().get("logins",
				new CacheManager.CacheConfig(10_000l, Duration.ofMinutes(5))
		);

		var roleService = getContext().get(com.condation.cms.api.feature.features.InjectorFeature.class)
				.injector().getInstance(com.condation.cms.auth.services.RoleService.class);
		RemoteMethodService remoteCallService = new RemoteMethodService(
				new com.condation.cms.auth.services.AuthorizationService(roleService));
		remoteCallService.init(moduleManager);

		try {
			Path managerRoot = getManagerResourceRoot();

            mapping.add(PathSpec.from("/manager/refresh"), new RefreshTokenHandler(getContext(), getRequestContext()));
			mapping.add(PathSpec.from("/manager/login"), new LoginResourceHandler(getContext(), getRequestContext()));
			//mapping.add(PathSpec.from("/manager/login.action"), new LoginHandler(getContext(), getRequestContext(), failedLoginsCounter));
			mapping.add(PathSpec.from("/manager/login.action"), new AjaxLoginHandler(getContext(), getRequestContext(), failedLoginsCounter, logins));
			mapping.add(PathSpec.from("/manager/logout"), new LogoutHandler(getContext(), getRequestContext()));

			mapping.add(PathSpec.from("/manager/upload"),
					new CompositeHttpHandler(List.of(
							new UIAuthHandler(getContext(), getRequestContext()),
							new CSRFHandler(getContext()),
							new UploadHandler(
									"/manager/upload",
									getContext().get(DBFeature.class).db().getFileSystem().resolve(Constants.Folders.ASSETS), 
									false
							)
					)));
			mapping.add(PathSpec.from("/manager/upload2"),
					new CompositeHttpHandler(List.of(
							new UIAuthHandler(getContext(), getRequestContext()),
							new CSRFHandler(getContext()),
							new UploadHandler(
									"/manager/upload2",
									getContext().get(DBFeature.class).db().getFileSystem().resolve(Constants.Folders.ASSETS),
									true
							)
					)));
			mapping.add(PathSpec.from("/manager/rpc"),
					new CompositeHttpHandler(List.of(
							new UIAuthHandler(getContext(), getRequestContext()),
							new CSRFHandler(getContext()),
							new RemoteCallHandler(remoteCallService, getContext(), getRequestContext())
					)));

			mapping.add(PathSpec.from("/manager/hooks"),
					new CompositeHttpHandler(List.of(
							new UIAuthHandler(getContext(), getRequestContext()),
							new CSRFHandler(getContext()),
							new HookHandler(hookSystem)
					)));

			mapping.add(PathSpec.from("/manager/actions/*"),
					new CompositeHttpHandler(List.of(
							new UIAuthHandler(getContext(), getRequestContext()),
							new JSActionHandler(managerRoot.resolve("actions"), "/manager/actions", getContext())
					)));

			mapping.add(PathSpec.from("/manager/bootstrap/*"),
					new PublicResourceHandler(
							getContext(),
							managerRoot,
							List.of(
									"bootstrap/bootstrap.bundle.min.js",
									"bootstrap/bootstrap.bundle.min.js.map",
									"bootstrap/bootstrap.min.css",
									"bootstrap/bootstrap-superhero.min.css",
									"bootstrap/bootstrap-condation.min.css",
									"bootstrap/bootstrap-icons.min.css",
									"bootstrap/fonts/bootstrap-icons.woff",
									"bootstrap/fonts/bootstrap-icons.woff2"
							)
					)
			);
			mapping.add(PathSpec.from("/manager/public/*"),
					new PublicResourceHandler(
							getContext(),
							managerRoot,
							List.of(
									"public/manager-login.js",
									"public/apps/menu-manager.svg",
									"public/apps/role-manager.svg",
									"public/apps/user-manager.svg"
							)
					)
			);

			mapping.add(PathSpec.from("/manager/*"),
					new CompositeHttpHandler(
							List.of(
									new UIAuthRedirectHandler(getContext(), getRequestContext()),
									new ResourceHandler(managerRoot, getContext(), getRequestContext())
							)
					)
			);

		} catch (Exception ex) {
			log.error(null, ex);
		}
		return mapping;
	}

}
