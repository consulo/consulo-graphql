package com.intellij.lang.jsgraphql.ide.config;

import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ExtensionAPI;
import consulo.project.Project;
import consulo.virtualFileSystem.VirtualFile;

@ExtensionAPI(ComponentScope.APPLICATION)
public interface GraphQLConfigSearchCustomizer {
  boolean isIgnoredConfig(Project project, VirtualFile file);
}
