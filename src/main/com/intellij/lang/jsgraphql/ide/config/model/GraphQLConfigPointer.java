package com.intellij.lang.jsgraphql.ide.config.model;

import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigProvider;
import consulo.project.Project;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

import java.util.Objects;

public final class GraphQLConfigPointer {
  private final @Nullable VirtualFile dir;
  private final @Nullable VirtualFile file;
  private final @Nullable String projectName;

  public GraphQLConfigPointer(@Nullable VirtualFile dir, @Nullable VirtualFile file, @Nullable String projectName) {
    this.dir = dir;
    this.file = file;
    this.projectName = projectName;
  }

  public @Nullable VirtualFile getDir() {
    return dir;
  }

  public @Nullable VirtualFile getFile() {
    return file;
  }

  public @Nullable String getProjectName() {
    return projectName;
  }

  public @Nullable GraphQLProjectConfig resolve(Project project) {
    GraphQLConfigProvider provider = GraphQLConfigProvider.getInstance(project);
    GraphQLConfig config = provider.getForConfigFile(file != null ? file : dir);
    return config != null ? config.findProject(projectName) : null;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof GraphQLConfigPointer that)) {
      return false;
    }
    return Objects.equals(dir, that.dir) && Objects.equals(file, that.file) && Objects.equals(projectName, that.projectName);
  }

  @Override
  public int hashCode() {
    return Objects.hash(dir, file, projectName);
  }

  @Override
  public String toString() {
    return "GraphQLConfigPointer(dir=" + dir + ", file=" + file + ", projectName=" + projectName + ")";
  }
}
