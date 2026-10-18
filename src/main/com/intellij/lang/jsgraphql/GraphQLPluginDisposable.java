package com.intellij.lang.jsgraphql;

import consulo.disposer.Disposable;
import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ServiceAPI;
import consulo.annotation.component.ServiceImpl;
import consulo.project.Project;
import jakarta.inject.Singleton;

@ServiceAPI(ComponentScope.PROJECT)
@ServiceImpl
@Singleton
public final class GraphQLPluginDisposable implements Disposable {
  public static Disposable getInstance(Project project) {
    return project.getInstance(GraphQLPluginDisposable.class);
  }

  @Override
  public void dispose() {
  }
}
