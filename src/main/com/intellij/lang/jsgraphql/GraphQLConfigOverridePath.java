/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql;

import org.jspecify.annotations.Nullable;

import java.util.Objects;

public final class GraphQLConfigOverridePath {
  private final String path;
  private final @Nullable String project;

  public GraphQLConfigOverridePath(String path, @Nullable String project) {
    this.path = path;
    this.project = project;
  }

  public String getPath() {
    return path;
  }

  public @Nullable String getProject() {
    return project;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof GraphQLConfigOverridePath that)) {
      return false;
    }
    return path.equals(that.path) && Objects.equals(project, that.project);
  }

  @Override
  public int hashCode() {
    return Objects.hash(path, project);
  }

  @Override
  public String toString() {
    return "GraphQLConfigOverridePath(path=" + path + ", project=" + project + ")";
  }
}
