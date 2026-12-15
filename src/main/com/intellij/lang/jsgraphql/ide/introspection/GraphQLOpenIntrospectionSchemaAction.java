/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 *
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.introspection;

import com.intellij.lang.jsgraphql.ide.config.model.GraphQLConfigEndpoint;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLSchemaPointer;
import com.intellij.lang.jsgraphql.ide.project.schemastatus.GraphQLEndpointsModel;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import com.intellij.lang.jsgraphql.ui.GraphQLUIProjectService;
import consulo.codeEditor.Editor;
import consulo.fileEditor.FileEditorManager;
import consulo.language.editor.CommonDataKeys;
import consulo.localize.LocalizeValue;
import consulo.platform.base.icon.PlatformIconGroup;
import consulo.project.Project;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.ui.ex.action.AnAction;
import consulo.ui.ex.action.AnActionEvent;
import consulo.ui.ex.action.AnActionWithSyncUpdate;
import consulo.virtualFileSystem.StandardFileSystems;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

public class GraphQLOpenIntrospectionSchemaAction extends AnAction implements AnActionWithSyncUpdate {
  public GraphQLOpenIntrospectionSchemaAction() {
    super(GraphQLLocalize.graphqlActionOpenIntrospectionSchemaTitle(), LocalizeValue.empty(), PlatformIconGroup.actionsEditsource());
  }

  @RequiredUIAccess
  @Override
  public void update(AnActionEvent e) {
    Editor editor = e.getData(CommonDataKeys.EDITOR_EVEN_IF_INACTIVE);
    if (editor == null) {
      return;
    }
    e.getPresentation().setEnabled(getOutputPath(editor) != null);
  }

  @RequiredUIAccess
  @Override
  public void actionPerformed(AnActionEvent e) {
    Project project = e.getData(Project.KEY);
    if (project == null) {
      return;
    }

    Editor editor = e.getData(CommonDataKeys.EDITOR_EVEN_IF_INACTIVE);
    String outputPath = editor != null ? getOutputPath(editor) : null;
    if (outputPath == null) {
      return;
    }
    VirtualFile file = StandardFileSystems.local().findFileByPath(outputPath);
    if (file != null) {
      FileEditorManager.getInstance(project).openFileAsync(file, true);
    }
  }

  private static @Nullable String getOutputPath(Editor editor) {
    GraphQLEndpointsModel endpointsModel = editor.getUserData(GraphQLUIProjectService.GRAPH_QL_ENDPOINTS_MODEL);
    GraphQLConfigEndpoint endpoint = endpointsModel != null ? endpointsModel.getSelected() : null;
    GraphQLSchemaPointer schemaPointer = endpoint != null ? endpoint.getSchemaPointer() : null;
    return schemaPointer != null ? schemaPointer.getOutputPath() : null;
  }
}
