/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.config.jsonSchema;

import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigConstants;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import consulo.logging.Logger;
import consulo.project.Project;
import consulo.virtualFileSystem.VirtualFile;
import consulo.virtualFileSystem.util.VirtualFileUtil;
import org.jspecify.annotations.Nullable;

import java.net.URL;
import java.util.List;
import java.util.Set;

public final class GraphQLConfigJsonSchemaProvider {
  private static final Logger LOG = Logger.getInstance(GraphQLConfigJsonSchemaProvider.class);

  private static final String[] MODERN_YML_JSON_CONFIGS = {
    GraphQLConfigConstants.GRAPHQL_CONFIG_JSON,
    GraphQLConfigConstants.GRAPHQL_CONFIG_YAML,
    GraphQLConfigConstants.GRAPHQL_CONFIG_YML,
    GraphQLConfigConstants.GRAPHQL_RC,
    GraphQLConfigConstants.GRAPHQL_RC_JSON,
    GraphQLConfigConstants.GRAPHQL_RC_YAML,
    GraphQLConfigConstants.GRAPHQL_RC_YML,
  };

  public List<GraphQLEmbeddedJsonSchemaFileProvider> getProviders(Project project) {
    return List.of(
      new GraphQLEmbeddedJsonSchemaFileProvider(
        "graphql-config-schema.json",
        GraphQLLocalize.graphqlConfigLegacySchemaName().get(),
        null,
        GraphQLConfigJsonSchemaProvider.class,
        "/schemas/",
        GraphQLConfigConstants.GRAPHQLCONFIG
      ),
      new GraphQLEmbeddedJsonSchemaFileProvider(
        "graphql-config.json",
        GraphQLLocalize.graphqlConfigSchemaName().get(),
        null,
        GraphQLConfigJsonSchemaProvider.class,
        "/schemas/",
        MODERN_YML_JSON_CONFIGS
      )
    );
  }

  private static @Nullable VirtualFile getResourceFile(Class<?> baseClass, String resourcePath) {
    URL url = baseClass.getResource(resourcePath);
    if (url == null) {
      LOG.error("Cannot find resource " + resourcePath);
      return null;
    }
    return VirtualFileUtil.findFileByURL(url);
  }

  public static final class GraphQLEmbeddedJsonSchemaFileProvider {
    private final String resourceName;
    private final @Nullable String presentableName;
    private final @Nullable String remoteSourceUrl;

    private final @Nullable VirtualFile schemaFile;
    private final Set<String> userFilename;

    private GraphQLEmbeddedJsonSchemaFileProvider(String resourceName,
                                                  @Nullable String presentableName,
                                                  @Nullable String remoteSourceUrl,
                                                  Class<?> clazz,
                                                  String pathToFilename,
                                                  String... files) {
      this.resourceName = resourceName;
      this.presentableName = presentableName;
      this.remoteSourceUrl = remoteSourceUrl;
      this.schemaFile = getResourceFile(clazz, pathToFilename + resourceName);
      this.userFilename = files.length == 0 ? Set.of(resourceName) : Set.of(files);
    }

    public boolean isAvailable(VirtualFile file) {
      return userFilename.contains(file.getName());
    }

    public String getName() {
      return resourceName;
    }

    public @Nullable VirtualFile getSchemaFile() {
      return schemaFile;
    }

    public String getPresentableName() {
      return presentableName != null ? presentableName : getName();
    }

    public boolean isUserVisible() {
      return presentableName != null;
    }

    public @Nullable String getRemoteSource() {
      return remoteSourceUrl;
    }
  }
}
