/*
 *  Copyright (c) 2015-present, Jim Kynde Meyer
 *  All rights reserved.
 *
 *  This source code is licensed under the MIT license found in the
 *  LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.actions;

import com.intellij.lang.jsgraphql.icons.GraphQLIcons;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import consulo.annotation.access.RequiredReadAction;
import consulo.annotation.component.ActionImpl;
import consulo.annotation.component.ActionParentRef;
import consulo.annotation.component.ActionRef;
import consulo.application.dumb.DumbAware;
import consulo.dataContext.DataContext;
import consulo.ide.action.CreateFileFromTemplateAction;
import consulo.ide.action.CreateFileFromTemplateDialog;
import consulo.language.psi.PsiDirectory;
import consulo.localize.LocalizeValue;
import consulo.module.Module;
import consulo.project.Project;

@ActionImpl(id = "GraphQLNewFileAction", parents = @ActionParentRef(@ActionRef(id = "NewGroup1")))
public class GraphQLNewFileAction extends CreateFileFromTemplateAction implements DumbAware {
  public GraphQLNewFileAction() {
    super(
      GraphQLLocalize.actionGraphqlNewFileActionText(),
      GraphQLLocalize.actionGraphqlNewFileActionDescription(),
      GraphQLIcons.Files.GraphQL
    );
  }

  @RequiredReadAction
  @Override
  protected boolean isAvailable(DataContext dataContext) {
    if (!super.isAvailable(dataContext)) {
      return false;
    }
    Module module = dataContext.getData(Module.KEY);
    return module != null;
  }

  @Override
  protected LocalizeValue getActionName(PsiDirectory directory, String newName, String templateName) {
    return GraphQLLocalize.graphqlActionCreateFileFromTemplateName(newName);
  }

  @Override
  protected void buildDialog(Project project, PsiDirectory directory, CreateFileFromTemplateDialog.Builder builder) {
    builder
      .setTitle(GraphQLLocalize.graphqlActionCreateFileFromTemplateDialogTitle())
      .addKind(
        GraphQLLocalize.graphqlActionCreateFileFromTemplateDialogKind(),
        GraphQLIcons.Files.GraphQL,
        "GraphQL File"
      );
  }
}
