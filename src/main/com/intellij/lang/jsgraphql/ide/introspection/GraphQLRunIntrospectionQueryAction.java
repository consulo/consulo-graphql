/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 *
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.introspection;

import com.intellij.lang.jsgraphql.ide.config.model.GraphQLConfigEndpoint;
import com.intellij.lang.jsgraphql.ide.project.schemastatus.GraphQLEndpointsModel;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import com.intellij.lang.jsgraphql.ui.GraphQLUIProjectService;
import consulo.codeEditor.Editor;
import consulo.language.editor.CommonDataKeys;
import consulo.localize.LocalizeValue;
import consulo.platform.base.icon.PlatformIconGroup;
import consulo.project.Project;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.ui.ex.action.AnAction;
import consulo.ui.ex.action.AnActionEvent;
import consulo.ui.ex.action.AnActionWithSyncUpdate;

public class GraphQLRunIntrospectionQueryAction extends AnAction implements AnActionWithSyncUpdate {
  public GraphQLRunIntrospectionQueryAction() {
    super(GraphQLLocalize.graphqlActionRunIntrospectionQueryTitle(), LocalizeValue.empty(), PlatformIconGroup.actionsRefresh());
  }

  @RequiredUIAccess
  @Override
  public void update(AnActionEvent e) {
    Editor editor = e.getData(CommonDataKeys.EDITOR_EVEN_IF_INACTIVE);
    if (editor == null) {
      return;
    }
    GraphQLEndpointsModel endpointsModel = editor.getUserData(GraphQLUIProjectService.GRAPH_QL_ENDPOINTS_MODEL);
    if (endpointsModel == null || endpointsModel.getSelectedItem() == null) {
      e.getPresentation().setEnabled(false);
      return;
    }
    boolean querying = Boolean.TRUE.equals(editor.getUserData(GraphQLUIProjectService.GRAPH_QL_EDITOR_QUERYING));
    e.getPresentation().setEnabled(!querying);
  }

  @RequiredUIAccess
  @Override
  public void actionPerformed(AnActionEvent e) {
    Project project = e.getData(Project.KEY);
    if (project == null) {
      return;
    }
    Editor editor = e.getData(CommonDataKeys.EDITOR_EVEN_IF_INACTIVE);
    if (editor == null) {
      return;
    }
    GraphQLEndpointsModel endpointsModel = editor.getUserData(GraphQLUIProjectService.GRAPH_QL_ENDPOINTS_MODEL);
    GraphQLConfigEndpoint endpoint = endpointsModel != null ? endpointsModel.getSelected() : null;
    if (endpoint == null) {
      return;
    }
    GraphQLIntrospectionService.getInstance(project).performIntrospectionQuery(endpoint);
  }
}
