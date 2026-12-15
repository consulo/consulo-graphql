/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.project.schemastatus;

import consulo.navigation.NavigationRunner;
import com.intellij.json.JsonFileType;
import com.intellij.lang.jsgraphql.ide.introspection.source.GraphQLGeneratedSourcesManager;
import com.intellij.lang.jsgraphql.types.language.SourceLocation;
import consulo.application.ReadAction;
import consulo.application.util.concurrent.AppExecutorUtil;
import consulo.navigation.OpenFileDescriptorFactory;
import consulo.project.Project;
import consulo.virtualFileSystem.StandardFileSystems;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

import java.util.concurrent.CompletableFuture;

public final class GraphQLTreeNodeNavigationUtil {
  private GraphQLTreeNodeNavigationUtil() {
  }

  public static CompletableFuture<?> openSourceLocation(Project project, SourceLocation location, boolean followGeneratedFile) {
    return CompletableFuture
      .supplyAsync(() -> findSourceFile(project, location, followGeneratedFile), AppExecutorUtil.getAppExecutorService())
      .thenAcceptAsync(sourceFile -> {
        if (sourceFile == null || project.isDisposed()) {
          return;
        }
        NavigationRunner.navigate(
          project,
          OpenFileDescriptorFactory.getInstance(project)
            .newBuilder(sourceFile)
            .line(location.getLine())
            .column(location.getColumn())
            .build(),
          true
        );
      }, project.getUIAccess());
  }

  private static @Nullable VirtualFile findSourceFile(Project project, SourceLocation location, boolean followGeneratedFile) {
    String sourceName = location.getSourceName();
    if (sourceName == null) {
      return null;
    }
    VirtualFile sourceFile = ReadAction.compute(() -> StandardFileSystems.local().findFileByPath(sourceName));
    if (sourceFile == null) {
      return null;
    }
    if (sourceFile.getFileType() == JsonFileType.INSTANCE && followGeneratedFile) {
      VirtualFile generatedSource = GraphQLGeneratedSourcesManager.getInstance(project).requestGeneratedFile(sourceFile);
      if (generatedSource != null) {
        // open the SDL file and not the JSON introspection file it was based on
        return generatedSource;
      }
    }
    return sourceFile;
  }
}
