package com.intellij.lang.jsgraphql.ide.config;

import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

import java.util.Objects;

final class GraphQLConfigOverride {
  private final VirtualFile file;
  private final @Nullable String projectName;

  GraphQLConfigOverride(VirtualFile file, @Nullable String projectName) {
    this.file = file;
    this.projectName = projectName;
  }

  public VirtualFile getFile() {
    return file;
  }

  public @Nullable String getProjectName() {
    return projectName;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof GraphQLConfigOverride that)) {
      return false;
    }
    return file.equals(that.file) && Objects.equals(projectName, that.projectName);
  }

  @Override
  public int hashCode() {
    return Objects.hash(file, projectName);
  }

  @Override
  public String toString() {
    return "GraphQLConfigOverride(file=" + file + ", projectName=" + projectName + ")";
  }
}
