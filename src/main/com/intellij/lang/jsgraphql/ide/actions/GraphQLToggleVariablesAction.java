/*
 *  Copyright (c) 2015-present, Jim Kynde Meyer
 *  All rights reserved.
 *
 *  This source code is licensed under the MIT license found in the
 *  LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.actions;

import com.intellij.lang.jsgraphql.icons.GraphQLIcons;
import com.intellij.lang.jsgraphql.ide.project.schemastatus.GraphQLEndpointsModel;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import com.intellij.lang.jsgraphql.ui.GraphQLUIProjectService;
import consulo.application.Application;
import consulo.application.ui.wm.IdeFocusManager;
import consulo.codeEditor.Editor;
import consulo.codeEditor.EditorKeys;
import consulo.codeEditor.ScrollingModel;
import consulo.ui.Component;
import consulo.ui.ModalityState;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.ui.ex.action.AnActionEvent;
import consulo.ui.ex.action.ToggleAction;
import consulo.util.dataholder.Key;
import org.jspecify.annotations.Nullable;

public class GraphQLToggleVariablesAction extends ToggleAction {
  private static final Key<Boolean> GRAPH_QL_VARIABLES_MODEL = Key.create("graphql.variables.model");

  public GraphQLToggleVariablesAction() {
    super(
      GraphQLLocalize.graphqlActionToggleVariablesEditorTitle(),
      GraphQLLocalize.graphqlActionToggleVariablesEditorDesc(),
      GraphQLIcons.UI.GraphQLVariables
    );
  }

  @Override
  public void update(AnActionEvent e) {
    super.update(e);
    Editor editor = e.getData(EditorKeys.EDITOR_EVEN_IF_INACTIVE);
    if (editor != null) {
      GraphQLEndpointsModel endpointsModel = editor.getUserData(GraphQLUIProjectService.GRAPH_QL_ENDPOINTS_MODEL);
      e.getPresentation().setEnabled(endpointsModel != null && endpointsModel.getSelectedItem() != null);
    }
  }

  @Override
  public boolean isSelected(AnActionEvent e) {
    Editor variablesEditor = getVariablesEditor(e);
    return variablesEditor != null && Boolean.TRUE.equals(variablesEditor.getUserData(GRAPH_QL_VARIABLES_MODEL));
  }

  @RequiredUIAccess
  @Override
  public void setSelected(AnActionEvent e, boolean state) {
    Editor variablesEditor = getVariablesEditor(e);
    if (variablesEditor == null) {
      return;
    }
    Editor queryEditor = variablesEditor.getUserData(GraphQLUIProjectService.GRAPH_QL_QUERY_EDITOR);
    if (queryEditor == null) {
      return;
    }
    ScrollingModel scroll = queryEditor.getScrollingModel();
    int currentScroll = scroll.getVerticalScrollOffset();
    variablesEditor.putUserData(GRAPH_QL_VARIABLES_MODEL, state);
    Component variablesComponent = variablesEditor.getUserData(GraphQLUIProjectService.GRAPH_QL_QUERY_COMPONENT);
    if (variablesComponent != null) {
      variablesComponent.setVisible(state);
    }
    if (state) {
      IdeFocusManager.getGlobalInstance().requestFocus(variablesEditor.getContentUIComponent(), true);
    }
    else {
      IdeFocusManager.getGlobalInstance().requestFocus(queryEditor.getContentUIComponent(), true);
    }

    // restore scroll position after the editor has had a chance to re-layout
    Application.get().invokeLater(() -> scroll.scrollVertically(currentScroll), ModalityState.nonModal());
  }

  private static @Nullable Editor getVariablesEditor(AnActionEvent e) {
    Editor editor = e.getData(EditorKeys.EDITOR_EVEN_IF_INACTIVE);
    if (editor != null) {
      Editor variablesEditor = editor.getUserData(GraphQLUIProjectService.GRAPH_QL_VARIABLES_EDITOR);
      return variablesEditor != null ? variablesEditor : editor;
    }
    return null;
  }
}
