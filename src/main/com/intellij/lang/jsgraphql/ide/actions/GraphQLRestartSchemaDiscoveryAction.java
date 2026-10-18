package com.intellij.lang.jsgraphql.ide.actions;

import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigProvider;
import com.intellij.lang.jsgraphql.ide.introspection.source.GraphQLGeneratedSourcesManager;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import consulo.annotation.component.ActionImpl;
import consulo.platform.base.icon.PlatformIconGroup;
import consulo.project.Project;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.ui.ex.action.AnAction;
import consulo.ui.ex.action.AnActionEvent;

@ActionImpl(id = GraphQLRestartSchemaDiscoveryAction.ACTION_ID)
public class GraphQLRestartSchemaDiscoveryAction extends AnAction {
  public static final String ACTION_ID = "GraphQLRestartSchemaDiscovery";

  public GraphQLRestartSchemaDiscoveryAction() {
    super(
      GraphQLLocalize.actionGraphqlRestartSchemaDiscoveryText(),
      GraphQLLocalize.actionGraphqlRestartSchemaDiscoveryDescription(),
      PlatformIconGroup.actionsRestart()
    );
  }

  @RequiredUIAccess
  @Override
  public void actionPerformed(AnActionEvent e) {
    Project project = e.getData(Project.KEY);
    if (project == null) {
      return;
    }

    GraphQLConfigProvider.getInstance(project).invalidate();
    GraphQLGeneratedSourcesManager.getInstance(project).reset();
  }
}
