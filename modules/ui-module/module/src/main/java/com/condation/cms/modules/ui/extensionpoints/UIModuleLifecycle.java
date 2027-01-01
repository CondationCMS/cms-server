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
import com.condation.cms.api.auth.Permissions;
import com.condation.cms.api.feature.features.WorkflowFeature;
import com.condation.cms.api.feature.features.WorkflowStatusFeature;
import com.condation.cms.api.module.SiteModuleContext;
import com.condation.cms.api.utils.ServerUtil;
import com.condation.cms.api.workflow.DefaultWFStatusProvider;
import com.condation.cms.api.workflow.WFStatusProvider;
import com.condation.cms.api.workflow.WFTransition;
import com.condation.cms.api.workflow.Workflow;
import com.condation.cms.api.workflow.WorkflowInstance;
import com.condation.cms.modules.ui.auth.RoleService;
import com.condation.modules.api.Context;
import com.condation.modules.api.ModuleLifeCycleExtension;
import com.condation.modules.api.annotation.Extension;
import java.util.Set;
import com.condation.cms.api.feature.features.SitePropertiesFeature;
import com.condation.cms.modules.ui.auth.UISessionService;

@Extension(ModuleLifeCycleExtension.class)
public class UIModuleLifecycle extends ModuleLifeCycleExtension<Context> {

	@Override
	public void init() {
		// Site features are registered when the module is activated.
	}

	@Override
	public void activate() {
		if (getContext() instanceof SiteModuleContext context) {
			context.add(RoleService.class, new RoleService(ServerUtil.getHome()));
			if (context.has(SitePropertiesFeature.class)) {
				context.add(UISessionService.class, new UISessionService(
						context.get(SitePropertiesFeature.class).siteProperties(), context));
			}
			context.add(WorkflowFeature.class, new WorkflowFeature(releaseWorkflow(WorkflowStatusFeature.resolve(context))));
		}
	}

	@Override
	public void deactivate() {
		if (getContext() instanceof SiteModuleContext context) {
			if (context.features.remove(UISessionService.class) instanceof UISessionService sessions) {
				sessions.close();
			}
			context.features.remove(RoleService.class);
			context.features.remove(WorkflowFeature.class);
		}
	}

	private Workflow releaseWorkflow(WFStatusProvider statusProvider) {
		var workflow = new WorkflowInstance("release", "Release", statusProvider);
		var statusKey = Constants.MetaFields.STATUS;
		var draft = DefaultWFStatusProvider.STATUS_DRAFT;
		var published = DefaultWFStatusProvider.STATUS_PUBLISHED;

		workflow.addTransition(new WFTransition(
				"publish",
				"Publish",
				"Sets the state of the node to published",
				published,
				node -> node.data().put(statusKey, published),
				node -> draft.equals(node.data().getOrDefault(statusKey, draft)),
				Set.of(Permissions.WORKFLOW_PUBLISH)));
		workflow.addTransition(new WFTransition(
				"unpublish",
				"Unpublish",
				"Sets the state of the node to draft",
				draft,
				node -> node.data().put(statusKey, draft),
				node -> published.equals(node.data().getOrDefault(statusKey, draft))));
		return workflow;
	}
}
