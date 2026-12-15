/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 *
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.actions;

import com.intellij.lang.jsgraphql.GraphQLFileType;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigFactory;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigProvider;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigSearchResult;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLConfig;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLProjectConfig;
import com.intellij.lang.jsgraphql.ide.notifications.GraphQLNotificationUtil;
import com.intellij.lang.jsgraphql.ide.resolve.GraphQLResolveUtil;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import com.intellij.lang.jsgraphql.psi.GraphQLPsiUtil;
import consulo.application.ReadAction;
import consulo.application.util.function.CommonProcessors;
import consulo.fileEditor.FileEditorManager;
import consulo.language.editor.ui.DefaultPsiElementCellRenderer;
import consulo.language.psi.PsiDirectory;
import consulo.language.psi.PsiFile;
import consulo.language.psi.PsiManager;
import consulo.localize.LocalizeValue;
import consulo.platform.base.icon.PlatformIconGroup;
import consulo.project.Project;
import consulo.project.ui.notification.Notification;
import consulo.project.ui.notification.NotificationAction;
import consulo.project.ui.notification.NotificationService;
import consulo.project.ui.notification.NotificationType;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.ui.ex.action.AnAction;
import consulo.ui.ex.action.AnActionEvent;
import consulo.ui.ex.awt.CollectionComboBoxModel;
import consulo.ui.ex.awt.ComboBox;
import consulo.ui.ex.awt.DialogWrapper;
import consulo.ui.ex.awt.NonOpaquePanel;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

import javax.swing.JComponent;
import java.awt.BorderLayout;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

public class GraphQLOpenConfigAction extends AnAction {
  public GraphQLOpenConfigAction() {
    super(GraphQLLocalize.graphqlActionOpenConfigFileTitle(), LocalizeValue.empty(), PlatformIconGroup.generalSettings());
  }

  @RequiredUIAccess
  @Override
  public void actionPerformed(AnActionEvent e) {
    Project project = e.getData(Project.KEY);
    PsiFile psiFile = e.getData(PsiFile.KEY);
    if (psiFile == null) {
      return;
    }
    VirtualFile virtualFile = GraphQLPsiUtil.getPhysicalVirtualFile(psiFile);
    if (project == null || virtualFile == null) {
      return;
    }
    GraphQLConfigProvider provider = GraphQLConfigProvider.getInstance(project);
    GraphQLProjectConfig config = ReadAction.compute(() -> provider.resolveProjectConfig(psiFile));
    // look for the closest one as a fallback for cases when a file is excluded
    // and not matched by the `resolveConfig` call
    VirtualFile configFile = config != null ? config.getFile() : null;
    if (configFile == null) {
      GraphQLConfigSearchResult searchResult = ReadAction.compute(() -> provider.findConfig(psiFile));
      GraphQLConfig closestConfig = searchResult != null ? searchResult.getConfig() : null;
      configFile = closestConfig != null ? closestConfig.getFile() : null;
    }
    if (configFile != null) {
      FileEditorManager fileEditorManager = FileEditorManager.getInstance(project);
      fileEditorManager.openFileAsync(configFile, true, true);
    }
    else if (config != null) {
      // TODO: create and show in-memory config
    }
    else {
      // no config associated, ask to create one
      Notification notification = NotificationService.getInstance()
        .newOfType(GraphQLNotificationUtil.NOTIFICATION_GROUP, NotificationType.INFORMATION)
        .title(GraphQLLocalize.graphqlNotificationConfigNotFoundTitle())
        .content(GraphQLLocalize.graphqlNotificationConfigNotFoundBody())
        .create();
      notification.addAction(
        NotificationAction.createExpiring(GraphQLLocalize.graphqlNotificationConfigNotFoundCreateAction(), (event, n) -> {
          createConfig(project, psiFile);
        })
      );
      notification.notify(project);
    }
  }

  @RequiredUIAccess
  private void createConfig(Project project, PsiFile psiFile) {
    VirtualFile virtualFile = GraphQLPsiUtil.getPhysicalVirtualFile(psiFile);
    if (virtualFile == null) {
      return;
    }
    Collection<VirtualFile> configDirectoryCandidates = getParentDirsUpToContentRoots(project, virtualFile);
    GraphQLConfigFactory configFactory = GraphQLConfigFactory.getInstance(project);
    if (configDirectoryCandidates.size() == 1) {
      configFactory.createAndOpenConfigFile(configDirectoryCandidates.iterator().next(), true);
    }
    else {
      GraphQLConfigDirectoryDialog dialog = new GraphQLConfigDirectoryDialog(project, configDirectoryCandidates);
      if (dialog.showAndGet()) {
        VirtualFile selectedDirectory = dialog.getSelectedDirectory();
        if (selectedDirectory != null) {
          configFactory.createAndOpenConfigFile(selectedDirectory, true);
        }
      }
    }
  }

  public static class GraphQLConfigDirectoryDialog extends DialogWrapper {

    private final ComboBox<PsiDirectory> comboBox;

    @RequiredUIAccess
    public GraphQLConfigDirectoryDialog(Project project, Collection<VirtualFile> candidates) {
      super(project);

      PsiManager psiManager = PsiManager.getInstance(project);
      List<PsiDirectory> configDirectoryCandidates = new ArrayList<>();
      for (VirtualFile candidate : candidates) {
        PsiDirectory directory = ReadAction.compute(() -> psiManager.findDirectory(candidate));
        if (directory != null) {
          configDirectoryCandidates.add(directory);
        }
      }

      comboBox = new ComboBox<>(new CollectionComboBoxModel<>(configDirectoryCandidates));
      comboBox.setRenderer(new DefaultPsiElementCellRenderer());
      comboBox.setMinimumAndPreferredWidth(450);
      if (comboBox.getItemCount() > 0) {
        comboBox.setSelectedIndex(0);
      }

      setTitle(GraphQLLocalize.graphqlDialogTitleSelectGraphqlConfigurationFolder());
      init();
      comboBox.requestFocus();
    }

    @Override
    public @Nullable JComponent getPreferredFocusedComponent() {
      return comboBox;
    }

    @Override
    protected @Nullable JComponent createCenterPanel() {
      NonOpaquePanel panel = new NonOpaquePanel(new BorderLayout());
      panel.add(comboBox, BorderLayout.NORTH);
      return panel;
    }

    public @Nullable VirtualFile getSelectedDirectory() {
      Object selectedItem = comboBox.getSelectedItem();
      return selectedItem instanceof PsiDirectory directory ? directory.getVirtualFile() : null;
    }
  }

  private Collection<VirtualFile> getParentDirsUpToContentRoots(
    Project project,
    VirtualFile virtualFile
  ) {
    if (GraphQLFileType.isGraphQLScratchFile(virtualFile)) {
      VirtualFile projectDir = project.getBaseDir();
      return projectDir != null ? List.of(projectDir) : Collections.emptyList();
    }
    else {
      CommonProcessors.CollectProcessor<VirtualFile> directoriesProcessor = new CommonProcessors.CollectProcessor<>();
      GraphQLResolveUtil.processDirectoriesUpToContentRoot(project, virtualFile, directoriesProcessor);
      return directoriesProcessor.getResults();
    }
  }
}
