package com.intellij.lang.jsgraphql.frameworks.gatsby;

import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigSearchCustomizer;
import consulo.annotation.component.ExtensionImpl;
import consulo.project.Project;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

@ExtensionImpl
public final class GraphQLGatsbyConfigSearchCustomizer implements GraphQLConfigSearchCustomizer {
  @Override
  public boolean isIgnoredConfig(Project project, VirtualFile file) {
    return isGatsbyGeneratedConfig(file.getParent());
  }

  private static boolean isGatsbyGeneratedConfig(@Nullable VirtualFile parent) {
    if (parent == null || !"typegen".equals(parent.getName())) return false;
    VirtualFile grandParent = parent.getParent();
    return grandParent != null && ".cache".equals(grandParent.getName());
  }
}
