/*
 *  Copyright (c) 2015-present, Jim Kynde Meyer
 *  All rights reserved.
 *
 *  This source code is licensed under the MIT license found in the
 *  LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.actions;

import com.intellij.json.JsonFileType;
import com.intellij.lang.jsgraphql.GraphQLFileType;
import com.intellij.lang.jsgraphql.ide.project.schemastatus.GraphQLEndpointsModel;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import com.intellij.lang.jsgraphql.ui.GraphQLUIProjectService;
import consulo.annotation.component.ActionImpl;
import consulo.annotation.component.ActionRef;
import consulo.codeEditor.Editor;
import consulo.codeEditor.EditorEx;
import consulo.codeEditor.EditorKeys;
import consulo.platform.base.icon.PlatformIconGroup;
import consulo.project.Project;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.ui.ex.action.AnAction;
import consulo.ui.ex.action.AnActionEvent;
import consulo.ui.ex.action.AnActionWithSyncUpdate;
import consulo.ui.ex.action.IdeActions;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

@ActionImpl(id = GraphQLExecuteEditorAction.ACTION_ID, shortcutFrom = @ActionRef(id = IdeActions.ACTION_EDITOR_SPLIT))
public class GraphQLExecuteEditorAction extends AnAction implements AnActionWithSyncUpdate {
  public static final String ACTION_ID = "GraphQLExecuteEditor";

  public GraphQLExecuteEditorAction() {
    super(
      GraphQLLocalize.actionGraphqlExecuteEditorText(),
      GraphQLLocalize.actionGraphqlExecuteEditorDescription(),
      PlatformIconGroup.actionsExecute()
    );
  }

  @Override
  public void update(AnActionEvent e) {
    final Editor editor = e.getData(EditorKeys.EDITOR_EVEN_IF_INACTIVE);
    if (editor != null) {
      final GraphQLEndpointsModel endpointsModel = editor.getUserData(GraphQLUIProjectService.GRAPH_QL_ENDPOINTS_MODEL);
      if (endpointsModel == null || endpointsModel.getSelectedItem() == null) {
        e.getPresentation().setEnabled(false);
        return;
      }
      boolean querying = Boolean.TRUE.equals(editor.getUserData(GraphQLUIProjectService.GRAPH_QL_EDITOR_QUERYING));
      e.getPresentation().setEnabled(!querying);
    }
  }

  @RequiredUIAccess
  @Override
  public void actionPerformed(AnActionEvent e) {
    VirtualFile virtualFile = e.getData(VirtualFile.KEY);
    final Project project = e.getData(Project.KEY);
    if (project == null) {
      return;
    }
    if (!isQueryableFile(project, virtualFile)) {
      return;
    }
    Editor editor = e.getData(Editor.KEY);
    if (!(editor instanceof EditorEx)) {
      return;
    }

    boolean querying = Boolean.TRUE.equals(editor.getUserData(GraphQLUIProjectService.GRAPH_QL_EDITOR_QUERYING));
    if (querying) {
      // already doing a query
      return;
    }
    Editor queryEditor = editor.getUserData(GraphQLUIProjectService.GRAPH_QL_QUERY_EDITOR);
    if (queryEditor != null) {
      // this action comes from the variables editor, so we need to resolve the query editor which contains the GraphQL
      editor = queryEditor;
      virtualFile = queryEditor instanceof EditorEx queryEditorEx ? queryEditorEx.getDataContext().getData(VirtualFile.KEY) : null;
    }
    if (virtualFile == null) {
      return;
    }
    GraphQLUIProjectService.getInstance(project).executeGraphQL(editor, virtualFile);
  }

  private static boolean isQueryableFile(Project project, @Nullable VirtualFile virtualFile) {
    if (virtualFile == null) {
      return false;
    }
    if (virtualFile.getFileType() == GraphQLFileType.INSTANCE) {
      return true;
    }
    if (GraphQLFileType.isGraphQLScratchFile(virtualFile)) {
      return true;
    }
    return virtualFile.getFileType() == JsonFileType.INSTANCE && Boolean.TRUE.equals(
      virtualFile.getUserData(GraphQLUIProjectService.IS_GRAPH_QL_VARIABLES_VIRTUAL_FILE));
  }
}
