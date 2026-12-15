/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.project.schemastatus;

import consulo.navigation.NavigationRunner;
import com.intellij.lang.jsgraphql.ide.validation.inspections.GraphQLInspection;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import com.intellij.lang.jsgraphql.schema.GraphQLTypeDefinitionUtil;
import com.intellij.lang.jsgraphql.schema.GraphQLUnexpectedSchemaError;
import com.intellij.lang.jsgraphql.types.GraphQLError;
import com.intellij.lang.jsgraphql.types.language.Node;
import com.intellij.lang.jsgraphql.types.language.SourceLocation;
import consulo.application.ReadAction;
import consulo.application.util.concurrent.AppExecutorUtil;
import consulo.language.editor.rawHighlight.HighlightDisplayLevel;
import consulo.language.plain.PlainTextLanguage;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFileFactory;
import consulo.navigation.OpenFileDescriptorFactory;
import consulo.project.Project;
import consulo.ui.ex.awt.tree.CachingSimpleNode;
import consulo.ui.ex.awt.tree.SimpleNode;
import consulo.ui.ex.awt.tree.SimpleTree;
import consulo.ui.image.Image;
import consulo.util.lang.ExceptionUtil;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

import java.awt.event.InputEvent;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Tree node for an error in a GraphQL schema
 */
public class GraphQLSchemaErrorNode extends CachingSimpleNode {
  private final Project myProject;
  private final GraphQLError error;

  public GraphQLSchemaErrorNode(Project project, @Nullable SimpleNode parent, GraphQLError error) {
    super(project, parent);
    myProject = project;
    this.error = error;

    myName = error.getMessage();

    SourceLocation location = getLocation();
    if (location != null) {
      String tooltip = getTooltip(location);
      if (tooltip != null) {
        getTemplatePresentation().setTooltip(tooltip);
      }
    }
    else if (error instanceof GraphQLUnexpectedSchemaError) {
      getTemplatePresentation().setLocationString(" - " + GraphQLLocalize.graphqlToolwindowSchemaErrorNodeTooltip().get());
    }

    setIconFromError(error);
  }

  private void setIconFromError(GraphQLError error) {
    @Nullable Image icon = HighlightDisplayLevel.ERROR.getIcon();
    Node<?> node = error.getNode();
    Class<? extends GraphQLInspection> inspectionClass = error.getInspectionClass();
    if (inspectionClass != null && node != null) {
      PsiElement element = GraphQLTypeDefinitionUtil.findElement(node, myProject);
      if (element != null) {
        icon = GraphQLInspection.getHighlightDisplayLevel(inspectionClass, element).getIcon();
      }
    }
    setIcon(icon);
  }

  @Override
  public void handleDoubleClickOrEnter(SimpleTree tree, InputEvent inputEvent) {
    SourceLocation location = getLocation();
    if (location != null && location.getSourceName() != null) {
      GraphQLTreeNodeNavigationUtil.openSourceLocation(myProject, location, false);
    }
    else if (error instanceof GraphQLUnexpectedSchemaError unexpectedSchemaError) {
      CompletableFuture
        .supplyAsync(() -> {
          String stackTrace = ExceptionUtil.getThrowableText(unexpectedSchemaError.getException());
          return ReadAction.compute(() -> PsiFileFactory.getInstance(myProject)
            .createFileFromText("graphql-error.txt", PlainTextLanguage.INSTANCE, stackTrace));
        }, AppExecutorUtil.getAppExecutorService())
        .thenAcceptAsync(file -> {
          VirtualFile virtualFile = file.getVirtualFile();
          if (virtualFile != null && !myProject.isDisposed()) {
            NavigationRunner.navigate(myProject, OpenFileDescriptorFactory.getInstance(myProject).newBuilder(virtualFile).build(), true);
          }
        }, myProject.getUIAccess());
    }
  }

  @Override
  public SimpleNode[] buildChildren() {
    return NO_CHILDREN;
  }

  @Override
  public boolean isAlwaysLeaf() {
    return true;
  }

  private @Nullable SourceLocation getLocation() {
    List<SourceLocation> locations = error.getLocations();
    return locations != null && !locations.isEmpty() ? locations.get(0) : null;
  }

  private static @Nullable String getTooltip(SourceLocation location) {
    if (location.getSourceName() == null || location.getLine() == -1 || location.getColumn() == -1) {
      return null;
    }
    else {
      return location.getSourceName() + ":" + location.getLine() + ":" + location.getColumn();
    }
  }
}
