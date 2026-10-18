package com.intellij.lang.jsgraphql.ide.config.loader;

import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ExtensionAPI;
import consulo.application.Application;
import consulo.project.Project;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

import java.util.Map;

@ExtensionAPI(ComponentScope.APPLICATION)
public interface GraphQLConfigCustomLoader {

  boolean accepts(VirtualFile file);

  @Nullable Map<?, ?> load(Project project, VirtualFile file);

  static @Nullable GraphQLConfigCustomLoader forFile(VirtualFile file) {
    return Application.get().getExtensionPoint(GraphQLConfigCustomLoader.class).findFirstSafe(it -> it.accepts(file));
  }
}
