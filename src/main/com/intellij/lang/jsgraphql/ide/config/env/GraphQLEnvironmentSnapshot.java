package com.intellij.lang.jsgraphql.ide.config.env;

import consulo.project.Project;
import consulo.util.lang.StringUtil;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;

public final class GraphQLEnvironmentSnapshot {
  public static final GraphQLEnvironmentSnapshot EMPTY = new GraphQLEnvironmentSnapshot(Collections.emptyMap());

  private final Map<String, @Nullable String> variables;

  private final boolean hasVariables;

  public GraphQLEnvironmentSnapshot(Map<String, @Nullable String> variables) {
    this.variables = variables;
    this.hasVariables = !variables.isEmpty();
  }

  public Map<String, @Nullable String> getVariables() {
    return variables;
  }

  public boolean hasMissingValues() {
    return hasMissingValues(null);
  }

  public boolean hasMissingValues(@Nullable Collection<String> nameFilter) {
    for (Map.Entry<String, @Nullable String> entry : variables.entrySet()) {
      if ((nameFilter == null || nameFilter.contains(entry.getKey())) && StringUtil.isEmptyOrSpaces(entry.getValue())) {
        return true;
      }
    }
    return false;
  }

  public boolean getHasVariables() {
    return hasVariables;
  }

  public GraphQLEnvironmentSnapshot update(Project project, VirtualFile dir) {
    return GraphQLConfigEnvironment.getInstance(project).createSnapshot(variables.keySet(), dir);
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof GraphQLEnvironmentSnapshot that)) {
      return false;
    }
    return variables.equals(that.variables);
  }

  @Override
  public int hashCode() {
    return variables.hashCode();
  }

  @Override
  public String toString() {
    // don't write env values to log
    return "GraphQLEnvironmentSnapshot(variables=" + String.join(", ", variables.keySet()) + ", hasMissingValues=" + hasMissingValues() + ")";
  }
}
