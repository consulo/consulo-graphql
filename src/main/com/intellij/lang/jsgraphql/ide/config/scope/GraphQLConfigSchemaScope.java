package com.intellij.lang.jsgraphql.ide.config.scope;

import com.intellij.lang.jsgraphql.ide.config.model.GraphQLProjectConfig;
import consulo.language.psi.scope.GlobalSearchScope;
import consulo.project.Project;
import consulo.virtualFileSystem.VirtualFile;

public final class GraphQLConfigSchemaScope extends GraphQLConfigScope {

  public GraphQLConfigSchemaScope(Project project, GlobalSearchScope baseScope, GraphQLProjectConfig config) {
    super(project, baseScope, config);
  }

  @Override
  protected boolean match(VirtualFile file) {
    if (!super.match(file)) {
      return false;
    }
    if (getProjectConfig().isDefault() && getProjectConfig().isRootEmpty()) {
      return true;
    }
    return getProjectConfig().matchesSchema(file);
  }
}
