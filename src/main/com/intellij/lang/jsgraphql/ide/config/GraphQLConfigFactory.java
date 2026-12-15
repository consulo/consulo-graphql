/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.config;

import com.intellij.lang.jsgraphql.ide.notifications.GraphQLNotificationUtil;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ServiceAPI;
import consulo.annotation.component.ServiceImpl;
import consulo.application.Application;
import consulo.fileEditor.FileEditorManager;
import consulo.language.codeStyle.CodeStyleManager;
import consulo.language.editor.WriteCommandAction;
import consulo.language.psi.PsiFile;
import consulo.language.psi.PsiManager;
import consulo.project.Project;
import consulo.project.ui.notification.NotificationService;
import consulo.virtualFileSystem.VirtualFile;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.function.Consumer;

@ServiceAPI(ComponentScope.PROJECT)
@ServiceImpl
@Singleton
public final class GraphQLConfigFactory {
  public static final String PREFERRED_CONFIG = GraphQLConfigConstants.GRAPHQL_CONFIG_YML;

  public static GraphQLConfigFactory getInstance(Project project) {
    return project.getInstance(GraphQLConfigFactory.class);
  }

  private final Project project;

  @Inject
  public GraphQLConfigFactory(Project project) {
    this.project = project;
  }

  public void createAndOpenConfigFile(VirtualFile configBaseDir, boolean openEditor) {
    createAndOpenConfigFile(configBaseDir, openEditor, outputStream -> {
      try (InputStream inputStream = GraphQLConfigFactory.class.getClassLoader().getResourceAsStream("META-INF/" + PREFERRED_CONFIG)) {
        if (inputStream != null) {
          inputStream.transferTo(outputStream);
        }
      }
      catch (IOException e) {
        throw new RuntimeException(e);
      }
    });
  }

  public void createAndOpenConfigFile(VirtualFile configBaseDir, boolean openEditor, Consumer<OutputStream> outputStreamConsumer) {
    if (project.isDisposed()) {
      return;
    }

    project.getUIAccess().give(() -> WriteCommandAction.runWriteCommandAction(
      project,
      GraphQLLocalize.graphqlActionCreateConfigFileCommand().get(),
      null,
      () -> {
        try {
          VirtualFile configFile = configBaseDir.createChildData(this, PREFERRED_CONFIG);
          try (OutputStream stream = configFile.getOutputStream(this)) {
            outputStreamConsumer.accept(stream);
          }
          PsiFile psiFile = PsiManager.getInstance(project).findFile(configFile);
          if (psiFile != null) {
            CodeStyleManager.getInstance(project).reformat(psiFile);
          }
          if (openEditor) {
            FileEditorManager.getInstance(project).openFileAsync(configFile, true, true);
          }
          project.getUIAccess().give(() -> Application.get().saveAll());
        }
        catch (IOException e) {
          NotificationService.getInstance()
            .newError(GraphQLNotificationUtil.NOTIFICATION_GROUP)
            .title(GraphQLLocalize.graphqlNotificationTitleUnableToCreate(PREFERRED_CONFIG))
            .content(GraphQLLocalize.graphqlNotificationContentUnableToCreateFileInDirectory(
              PREFERRED_CONFIG, configBaseDir.getPath(), String.valueOf(e.getMessage())))
            .notify(null);
        }
      }
    ));
  }
}
