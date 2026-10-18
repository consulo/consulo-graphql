package com.intellij.lang.jsgraphql.ide.actions;

import com.intellij.lang.jsgraphql.icons.GraphQLIcons;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigFactory;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import consulo.annotation.component.ActionImpl;
import consulo.annotation.component.ActionParentRef;
import consulo.annotation.component.ActionRef;
import consulo.application.Application;
import consulo.dataContext.DataContext;
import consulo.language.editor.util.IdeView;
import consulo.module.Module;
import consulo.project.Project;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.ui.ex.action.AnAction;
import consulo.ui.ex.action.AnActionEvent;
import consulo.ui.ex.action.AnActionWithSyncUpdate;
import consulo.ui.ex.action.Presentation;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

@ActionImpl(id = "GraphQLCreateConfigFile", parents = @ActionParentRef(@ActionRef(id = "NewGroup1")))
public class GraphQLCreateConfigFileAction extends AnAction implements AnActionWithSyncUpdate {
  public GraphQLCreateConfigFileAction() {
    super(
      GraphQLLocalize.actionGraphqlCreateConfigFileText(),
      GraphQLLocalize.actionGraphqlCreateConfigFileDescription(),
      GraphQLIcons.Files.GraphQLConfig
    );
  }

  @RequiredUIAccess
  @Override
  public void actionPerformed(AnActionEvent e) {
    Project project = e.getData(Project.KEY);
    if (project != null) {
      VirtualFile virtualFile = getActionDirectory(e);
      if (virtualFile != null) {
        GraphQLConfigFactory.getInstance(project).createAndOpenConfigFile(virtualFile, true);
        Application.get().saveAll();
      }
    }
  }

  @Override
  public void update(AnActionEvent e) {
    boolean isAvailable = false;
    if (e.getData(Project.KEY) != null) {
      DataContext dataContext = e.getDataContext();
      IdeView view = dataContext.getData(IdeView.KEY);
      if (view != null && view.getDirectories().length > 0) {
        Module module = dataContext.getData(Module.KEY);
        if (module != null) {
          VirtualFile actionDirectory = getActionDirectory(e);
          if (actionDirectory != null) {
            isAvailable = actionDirectory.findChild(GraphQLConfigFactory.PREFERRED_CONFIG) == null;
          }
        }
      }
    }
    Presentation presentation = e.getPresentation();
    presentation.setVisible(isAvailable);
    presentation.setEnabled(isAvailable);
  }

  private static @Nullable VirtualFile getActionDirectory(AnActionEvent e) {
    VirtualFile virtualFile = e.getDataContext().getData(VirtualFile.KEY);
    if (virtualFile != null) {
      if (!virtualFile.isDirectory()) {
        virtualFile = virtualFile.getParent();
      }
    }
    return virtualFile;
  }
}
