package com.intellij.lang.jsgraphql.ide.resolve;

import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ServiceAPI;
import consulo.annotation.component.ServiceImpl;
import consulo.component.util.ModificationTracker;
import consulo.component.util.SimpleModificationTracker;
import consulo.module.content.ProjectRootManager;
import consulo.project.Project;
import consulo.virtualFileSystem.VirtualFileManager;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

@ServiceAPI(ComponentScope.PROJECT)
@ServiceImpl
@Singleton
public final class GraphQLScopeDependency implements ModificationTracker {
  private final ProjectRootManager projectRootManager;
  private final SimpleModificationTracker modificationTracker = new SimpleModificationTracker();

  @Inject
  public GraphQLScopeDependency(Project project) {
    projectRootManager = ProjectRootManager.getInstance(project);
  }

  @Override
  public long getModificationCount() {
    return VirtualFileManager.VFS_STRUCTURE_MODIFICATIONS.getModificationCount() +
           projectRootManager.getModificationCount() +
           modificationTracker.getModificationCount();
  }

  public void update() {
    modificationTracker.incModificationCount();
  }

  public static GraphQLScopeDependency getInstance(Project project) {
    return project.getInstance(GraphQLScopeDependency.class);
  }
}
