/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 *
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.introspection;

import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import consulo.annotation.component.ActionImpl;
import consulo.platform.base.icon.PlatformIconGroup;
import consulo.project.Project;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.ui.ex.action.AnAction;
import consulo.ui.ex.action.AnActionEvent;
import consulo.ui.ex.action.AnActionWithSyncUpdate;

@ActionImpl(id = GraphQLRerunLatestIntrospectionAction.ACTION_ID)
public class GraphQLRerunLatestIntrospectionAction extends AnAction implements AnActionWithSyncUpdate {
  public static final String ACTION_ID = "GraphQLRerunLatestIntrospection";

  public GraphQLRerunLatestIntrospectionAction() {
    super(
      GraphQLLocalize.actionGraphqlRerunLatestIntrospectionText(),
      GraphQLLocalize.actionGraphqlRerunLatestIntrospectionDescription(),
      PlatformIconGroup.actionsRerun()
    );
  }

  @RequiredUIAccess
  @Override
  public void update(AnActionEvent e) {
    Project project = e.getData(Project.KEY);
    if (project == null) {
      return;
    }
    boolean enabled = false;
    GraphQLIntrospectionTask latestIntrospection = GraphQLIntrospectionService.getInstance(project).getLatestIntrospection();
    if (latestIntrospection != null) {
      enabled = true;
      e.getPresentation().setText(
        GraphQLLocalize.graphqlActionRerunLatestIntrospectionSchemaTitle(latestIntrospection.getEndpoint().getDisplayName())
      );
    }
    e.getPresentation().setEnabled(enabled);
  }

  @RequiredUIAccess
  @Override
  public void actionPerformed(AnActionEvent e) {
    Project project = e.getData(Project.KEY);
    if (project == null) {
      return;
    }
    GraphQLIntrospectionTask latestIntrospection = GraphQLIntrospectionService.getInstance(project).getLatestIntrospection();
    if (latestIntrospection != null) {
      latestIntrospection.run();
    }
  }
}
