/*
 *  Copyright (c) 2015-present, Jim Kynde Meyer
 *  All rights reserved.
 *
 *  This source code is licensed under the MIT license found in the
 *  LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.actions;

import com.intellij.lang.jsgraphql.psi.GraphQLFile;
import com.intellij.lang.jsgraphql.ui.GraphQLUIProjectService;
import consulo.annotation.component.ExtensionImpl;
import consulo.codeEditor.Caret;
import consulo.codeEditor.Editor;
import consulo.codeEditor.action.EditorActionHandler;
import consulo.codeEditor.action.ExtensionEditorActionHandler;
import consulo.dataContext.DataContext;
import consulo.language.psi.PsiFile;
import consulo.ui.ex.action.ActionManager;
import consulo.ui.ex.action.ActionPlaces;
import consulo.ui.ex.action.AnAction;
import consulo.ui.ex.action.AnActionEvent;
import consulo.ui.ex.action.IdeActions;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

/**
 * Control+Enter is "split line" by default in IDEA and the GraphQL editor uses that binding to execute queries for .graphqil files.
 * This EditorActionHandler stops that default behavior and runs the "execute GraphQL" action.
 */
@ExtensionImpl
public final class GraphQLExecuteEditorActionHandler extends EditorActionHandler implements ExtensionEditorActionHandler {

  private @Nullable EditorActionHandler myDelegate;

  @Override
  public void init(@Nullable EditorActionHandler originalHandler) {
    myDelegate = originalHandler;
  }

  @Override
  public String getActionId() {
    return IdeActions.ACTION_EDITOR_SPLIT;
  }

  @Override
  protected void doExecute(Editor editor, @Nullable Caret caret, DataContext dataContext) {
    PsiFile file = dataContext.getData(PsiFile.KEY);
    if (file instanceof GraphQLFile || isQueryVariablesFile(dataContext)) {
      final AnAction executeGraphQLAction = ActionManager.getInstance().getAction(GraphQLExecuteEditorAction.ACTION_ID);
      if (executeGraphQLAction != null) {
        final AnActionEvent actionEvent = AnActionEvent.createFromInputEvent(null, ActionPlaces.EDITOR_TOOLBAR,
                                                                             executeGraphQLAction.getTemplatePresentation(), dataContext);
        executeGraphQLAction.actionPerformed(actionEvent);
        return;
      }
    }
    if (myDelegate != null) {
      myDelegate.execute(editor, caret, dataContext);
    }
  }

  private boolean isQueryVariablesFile(DataContext dataContext) {
    final VirtualFile virtualFile = dataContext.getData(VirtualFile.KEY);
    return virtualFile != null && Boolean.TRUE.equals(
      virtualFile.getUserData(GraphQLUIProjectService.IS_GRAPH_QL_VARIABLES_VIRTUAL_FILE));
  }
}
