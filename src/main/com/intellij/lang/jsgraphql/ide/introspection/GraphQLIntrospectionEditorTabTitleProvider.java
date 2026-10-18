/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 *
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.introspection;

import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigProvider;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLConfig;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLProjectConfig;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLSchemaPointer;
import com.intellij.lang.jsgraphql.ide.introspection.remote.GraphQLRemoteSchemasRegistry;
import com.intellij.lang.jsgraphql.ide.introspection.source.GraphQLGeneratedSourcesManager;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import consulo.annotation.component.ExtensionImpl;
import consulo.application.ReadAction;
import consulo.fileEditor.EditorTabTitleProvider;
import consulo.fileEditor.UniqueVFilePathBuilder;
import consulo.project.Project;
import consulo.util.io.FileUtil;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

@ExtensionImpl
public class GraphQLIntrospectionEditorTabTitleProvider implements EditorTabTitleProvider {
  @Override
  public @Nullable String getEditorTabTitle(Project project, VirtualFile file) {
    GraphQLGeneratedSourcesManager generatedSourcesManager = GraphQLGeneratedSourcesManager.getInstance(project);
    if (generatedSourcesManager.isGeneratedFile(file)) {
      VirtualFile sourceFile = generatedSourcesManager.getSourceFile(file);
      if (sourceFile == null) {
        return null;
      }
      String path = ReadAction.compute(() -> UniqueVFilePathBuilder.getInstance().getUniqueVirtualFilePath(project, sourceFile));
      return GraphQLLocalize.graphqlTabTitleGraphqlSchema(path).get();
    }
    GraphQLRemoteSchemasRegistry schemasRegistry = GraphQLRemoteSchemasRegistry.getInstance(project);
    if (schemasRegistry.isRemoteSchemaFile(file)) {
      GraphQLConfig config = GraphQLConfigProvider.getInstance(project).getForConfigFile(schemasRegistry.getSourceFile(file));
      if (config == null) {
        return null;
      }

      for (GraphQLProjectConfig projectConfig : config.getProjects().values()) {
        for (GraphQLSchemaPointer pointer : projectConfig.getSchema()) {
          if (pointer.isRemote() && FileUtil.pathsEqual(pointer.getOutputPath(), file.getPath())) {
            return GraphQLLocalize.graphqlTabTitleGraphqlSchema(pointer.getUrl()).get();
          }
        }
      }
      return null;
    }
    return null;
  }
}
