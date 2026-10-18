package com.intellij.lang.jsgraphql.ide.config;

import com.intellij.lang.jsgraphql.ide.config.model.GraphQLConfig;
import org.jspecify.annotations.Nullable;

public final class GraphQLConfigSearchResult {
  private final GraphQLConfig config;
  private final @Nullable String projectName;

  public GraphQLConfigSearchResult(GraphQLConfig config) {
    this(config, null);
  }

  public GraphQLConfigSearchResult(GraphQLConfig config, @Nullable String projectName) {
    this.config = config;
    this.projectName = projectName;
  }

  public GraphQLConfig getConfig() {
    return config;
  }

  public @Nullable String getProjectName() {
    return projectName;
  }
}
