package com.intellij.lang.jsgraphql.ide.config.env;

import com.intellij.lang.jsgraphql.GraphQLFileType;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigConstants;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigProvider;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLConfig;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLProjectConfig;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import consulo.annotation.component.ActionImpl;
import consulo.annotation.component.ActionParentRef;
import consulo.annotation.component.ActionRef;
import consulo.application.concurrent.coroutine.ReadLock;
import consulo.codeEditor.Editor;
import consulo.document.FileDocumentManager;
import consulo.localize.LocalizeValue;
import consulo.platform.base.icon.PlatformIconGroup;
import consulo.project.Project;
import consulo.ui.UIAction;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.ui.ex.action.ActionPlaces;
import consulo.ui.ex.action.AnAction;
import consulo.ui.ex.action.AnActionEvent;
import consulo.ui.ex.action.AnActionWithAsyncUpdate;
import consulo.ui.ex.action.IdeActions;
import consulo.ui.ex.action.coroutine.ActionSafeReadLock;
import consulo.util.concurrent.coroutine.Coroutine;
import consulo.util.concurrent.coroutine.CoroutineScope;
import consulo.virtualFileSystem.VirtualFile;

import java.util.Optional;

@ActionImpl(
  id = GraphQLEditEnvironmentVariablesAction.ACTION_ID,
  parents = @ActionParentRef(@ActionRef(id = IdeActions.GROUP_EDITOR_POPUP))
)
public final class GraphQLEditEnvironmentVariablesAction extends AnAction implements AnActionWithAsyncUpdate {
  public static final String ACTION_ID = "GraphQLEditEnvironmentVariables";

  public GraphQLEditEnvironmentVariablesAction() {
    super(GraphQLLocalize.actionGraphqlEditEnvironmentVariablesText(), LocalizeValue.empty(), PlatformIconGroup.generalSettings());
  }

  @Override
  public Coroutine<?, ?> updateAsync(AnActionEvent e) {
    return ActionSafeReadLock.<Object, Object>run(e, presentation -> {
      // a local file shown in an editor is the file of the context, known without the lock: one which is neither a config
      // nor, in the toolbar, a GraphQL file has no environment
      Editor editor = e.getData(Editor.KEY);
      VirtualFile file = editor != null ? FileDocumentManager.getInstance().getFile(editor.getDocument()) : null;
      boolean noEnvironment = e.getData(Project.KEY) != null &&
                              file != null && file.isValid() && file.isInLocalFileSystem() &&
                              !GraphQLConfigConstants.CONFIG_NAMES.contains(file.getName()) &&
                              !(GraphQLFileType.isGraphQLFile(file) && ActionPlaces.EDITOR_TOOLBAR.equals(e.getPlace()));
      presentation.setEnabledAndVisible(!noEnvironment);
    }, presentation -> {
      Project project = e.getData(Project.KEY);
      if (project == null) return;
      VirtualFile virtualFile = e.getData(VirtualFile.KEY);
      if (virtualFile == null) return;
      GraphQLConfigProvider provider = GraphQLConfigProvider.getInstance(project);
      boolean inToolbar = ActionPlaces.EDITOR_TOOLBAR.equals(e.getPlace());

      GraphQLEnvironmentSnapshot environment;
      if (GraphQLConfigConstants.CONFIG_NAMES.contains(virtualFile.getName())) {
        GraphQLConfig config = provider.getForConfigFile(virtualFile);
        environment = config != null ? config.getEnvironment() : null;
      }
      else if (GraphQLFileType.isGraphQLFile(virtualFile) && inToolbar) {
        GraphQLProjectConfig projectConfig = provider.resolveProjectConfig(virtualFile);
        environment = projectConfig != null ? projectConfig.getRootConfig().getEnvironment() : null;
      }
      else {
        environment = null;
      }

      boolean isEnabled = environment != null && environment.getHasVariables();
      boolean isVisible = environment != null;

      LocalizeValue title;
      if (inToolbar) {
        title = GraphQLLocalize.graphqlActionEditEnvironmentVariablesToolbarTitle();
      }
      else {
        title = GraphQLLocalize.actionGraphqlEditEnvironmentVariablesText();
      }

      presentation.setText(title);
      presentation.setEnabled(isEnabled);
      presentation.setVisible(isVisible);
    }).toCoroutine();
  }

  @Override
  @RequiredUIAccess
  public void actionPerformed(AnActionEvent e) {
    Project project = e.getData(Project.KEY);
    if (project == null) return;
    VirtualFile virtualFile = e.getData(VirtualFile.KEY);
    if (virtualFile == null) return;
    GraphQLConfigProvider provider = GraphQLConfigProvider.getInstance(project);

    CoroutineScope.launchAsync(
      project.coroutineContext(),
      () -> Coroutine
        .first(ReadLock.<Object, Optional<GraphQLConfig>>apply(ignored -> {
          GraphQLConfig config;
          if (GraphQLConfigConstants.CONFIG_NAMES.contains(virtualFile.getName())) {
            config = provider.getForConfigFile(virtualFile);
          }
          else {
            GraphQLProjectConfig projectConfig = provider.resolveProjectConfig(virtualFile);
            config = projectConfig != null ? projectConfig.getRootConfig() : null;
          }
          return Optional.ofNullable(config);
        }))
        .then(UIAction.<Optional<GraphQLConfig>, Optional<GraphQLConfig>>apply(config -> {
          config.ifPresent(it -> new GraphQLEnvironmentVariablesDialog(project, it.getEnvironment(), it.getDir(), false).show());
          return config;
        }))
    );
  }
}
