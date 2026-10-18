/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 *
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.config.model;

import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigUtil;
import com.intellij.lang.jsgraphql.ide.config.env.GraphQLEnvironmentSnapshot;
import com.intellij.lang.jsgraphql.ide.config.env.GraphQLExpandVariableContext;
import com.intellij.lang.jsgraphql.ide.config.loader.GraphQLRawEndpoint;
import com.intellij.lang.jsgraphql.ide.config.loader.GraphQLRawSchemaPointer;
import consulo.project.Project;
import consulo.util.io.URLUtil;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;

// NOTE: update hashCode and equals when changed
public final class GraphQLConfigEndpoint {
  private final Project project;
  private final GraphQLRawEndpoint rawData;
  private final VirtualFile dir;
  private final boolean isLegacy;
  private final GraphQLEnvironmentSnapshot environment;
  private final @Nullable GraphQLRawSchemaPointer rawSchemaPointer;
  private final @Nullable GraphQLProjectConfig config;

  private final @Nullable String key;

  private final @Nullable String url;

  private final String displayName;

  private final Map<String, @Nullable Object> headers;

  private final @Nullable VirtualFile file;

  private final @Nullable String projectName;

  private final @Nullable Boolean introspect;

  private final boolean isValidUrl;

  private final @Nullable GraphQLSchemaPointer schemaPointer;

  private final Collection<String> usedVariables;

  public GraphQLConfigEndpoint(Project project,
                               GraphQLRawEndpoint rawData,
                               VirtualFile dir,
                               boolean isLegacy,
                               GraphQLEnvironmentSnapshot environment,
                               @Nullable GraphQLRawSchemaPointer rawSchemaPointer,
                               @Nullable GraphQLProjectConfig config) {
    this.project = project;
    this.rawData = rawData;
    this.dir = dir;
    this.isLegacy = isLegacy;
    this.environment = environment;
    this.rawSchemaPointer = rawSchemaPointer;
    this.config = config;

    key = rawData.getName() != null ? rawData.getName() : rawData.getUrl(); // raw url is used intentionally

    url = GraphQLExpandVariableContext.expandVariables(rawData.getUrl(), createExpandContext());

    VirtualFile configFile = config != null ? config.getFile() : null;
    if (rawData.getName() != null) {
      displayName = rawData.getName();
    }
    else if (url != null) {
      displayName = url;
    }
    else if (configFile != null) {
      displayName = configFile.getName();
    }
    else {
      displayName = dir.getPath();
    }

    Map<String, @Nullable Object> parsedHeaders =
      GraphQLConfigUtil.parseMap(GraphQLExpandVariableContext.expandVariables(rawData.getHeaders(), createExpandContext()));
    headers = parsedHeaders != null ? parsedHeaders : Collections.emptyMap();

    file = configFile;

    projectName = config != null ? config.getName() : null;

    introspect = rawData.getIntrospect();

    isValidUrl = url != null && URLUtil.canContainUrl(url);

    schemaPointer = rawSchemaPointer != null ? new GraphQLSchemaPointer(project, dir, rawSchemaPointer, isLegacy, environment) : null;

    usedVariables = GraphQLExpandVariableContext.extractEnvironmentVariables(project, isLegacy, rawData.getUrl(), rawData.getHeaders());
  }

  public GraphQLRawEndpoint getRawData() {
    return rawData;
  }

  public VirtualFile getDir() {
    return dir;
  }

  public boolean isLegacy() {
    return isLegacy;
  }

  public GraphQLEnvironmentSnapshot getEnvironment() {
    return environment;
  }

  public @Nullable GraphQLProjectConfig getConfig() {
    return config;
  }

  public @Nullable String getKey() {
    return key;
  }

  public @Nullable String getUrl() {
    return url;
  }

  public String getDisplayName() {
    return displayName;
  }

  public Map<String, @Nullable Object> getHeaders() {
    return headers;
  }

  public @Nullable VirtualFile getFile() {
    return file;
  }

  public @Nullable String getProjectName() {
    return projectName;
  }

  public @Nullable Boolean getIntrospect() {
    return introspect;
  }

  public boolean isValidUrl() {
    return isValidUrl;
  }

  public @Nullable GraphQLSchemaPointer getSchemaPointer() {
    return schemaPointer;
  }

  public Collection<String> getUsedVariables() {
    return usedVariables;
  }

  public GraphQLConfigEndpoint withUpdatedEnvironment() {
    return new GraphQLConfigEndpoint(project, rawData, dir, isLegacy, environment.update(project, dir), rawSchemaPointer, config);
  }

  private GraphQLExpandVariableContext createExpandContext() {
    return new GraphQLExpandVariableContext(project, dir, isLegacy, environment);
  }

  @Override
  public String toString() {
    String endpointName = displayName;
    String endpointUrl = url;

    if (endpointUrl == null) {
      return endpointName;
    }
    else if (endpointName.equals(endpointUrl)) {
      return endpointUrl;
    }
    else {
      return displayName + " - " + url;
    }
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) return true;
    if (other == null || getClass() != other.getClass()) return false;

    GraphQLConfigEndpoint that = (GraphQLConfigEndpoint)other;

    if (!project.equals(that.project)) return false;
    if (!rawData.equals(that.rawData)) return false;
    if (!dir.equals(that.dir)) return false;
    if (isLegacy != that.isLegacy) return false;
    if (!environment.equals(that.environment)) return false;
    return Objects.equals(rawSchemaPointer, that.rawSchemaPointer);
  }

  @Override
  public int hashCode() {
    int result = project.hashCode();
    result = 31 * result + rawData.hashCode();
    result = 31 * result + dir.hashCode();
    result = 31 * result + Boolean.hashCode(isLegacy);
    result = 31 * result + environment.hashCode();
    result = 31 * result + (rawSchemaPointer != null ? rawSchemaPointer.hashCode() : 0);
    return result;
  }
}
