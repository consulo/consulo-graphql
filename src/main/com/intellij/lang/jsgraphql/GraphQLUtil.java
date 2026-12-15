/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql;

import consulo.ui.UIAccess;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigConstants;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLConfig;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLConfigEndpoint;
import com.intellij.lang.jsgraphql.ui.GraphQLUIProjectService;
import consulo.application.ApplicationManager;
import consulo.fileEditor.FileEditor;
import consulo.fileEditor.FileEditorManager;
import consulo.fileEditor.TextEditor;
import consulo.language.scratch.RootType;
import consulo.language.scratch.ScratchFileService;
import consulo.logging.Logger;
import consulo.project.Project;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.undoRedo.CommandProcessor;
import consulo.undoRedo.UndoConfirmationPolicy;
import consulo.util.io.FileUtil;
import consulo.util.lang.StringUtil;
import consulo.virtualFileSystem.VirtualFile;
import consulo.virtualFileSystem.util.VirtualFileUtil;
import org.jspecify.annotations.Nullable;

import java.io.IOException;

public final class GraphQLUtil {
  private static final Logger LOG = Logger.getInstance(GraphQLUtil.class);

  public static final String GRAPHQL_CACHE_DIR_NAME = "graphql";

  private GraphQLUtil() {
  }

  public static <T> @Nullable T asSafely(@Nullable Object value, Class<T> type) {
    return type.isInstance(value) ? type.cast(value) : null;
  }

  @RequiredUIAccess
  public static void createScratchFromEndpoint(Project project, GraphQLConfigEndpoint endpoint) {
    createScratchFromEndpoint(project, endpoint, false);
  }

  @RequiredUIAccess
  public static void createScratchFromEndpoint(Project project, GraphQLConfigEndpoint endpoint, boolean openInEditor) {
    VirtualFile endpointFile = endpoint.getFile();
    VirtualFile scratchFile =
      createScratchFile(project, endpointFile != null ? endpointFile.getPath() : endpoint.getDir().getPath(), endpoint.getProjectName());
    if (openInEditor && scratchFile != null) {
      FileEditorManager.getInstance(project).openFileAsync(scratchFile, true).whenCompleteAsync((result, error) -> {
        if (error != null || result == null) {
          return;
        }
        for (FileEditor editor : result.getEditors()) {
          if (editor instanceof TextEditor textEditor) {
            var endpointsModel = textEditor.getEditor().getUserData(GraphQLUIProjectService.GRAPH_QL_ENDPOINTS_MODEL);
            if (endpointsModel != null) {
              endpointsModel.setSelectedItem(endpoint);
            }
          }
        }
      }, UIAccess.current());
    }
  }

  @RequiredUIAccess
  public static @Nullable VirtualFile createScratchFile(Project project, String path, @Nullable String projectName) {
    String comment = createOverrideConfigComment(path, projectName);
    String text = comment + "\n\nquery ScratchQuery {\n\n}";
    try {
      return CommandProcessor.getInstance().<VirtualFile>newCommand()
        .project(project)
        .undoConfirmationPolicy(UndoConfirmationPolicy.REQUEST_CONFIRMATION)
        .inWriteAction()
        .inGlobalUndoAction()
        .canThrow(IOException.class)
        .compute(() -> {
          ScratchFileService fileService = ScratchFileService.getInstance();
          VirtualFile file = fileService.findFile(RootType.findById("scratches"), "scratch.graphql", ScratchFileService.Option.create_new_always);
          fileService.getScratchesMapping().setMapping(file, GraphQLLanguage.INSTANCE);
          VirtualFileUtil.saveText(file, text);
          return file;
        });
    }
    catch (IOException e) {
      LOG.error("Unable to create a GraphQL scratch file", e);
      return null;
    }
  }

  public static String createOverrideConfigComment(String path, @Nullable String projectName) {
    StringBuilder builder = new StringBuilder();
    builder.append("# ");
    builder.append(GraphQLConfigConstants.CONFIG_OVERRIDE_COMMENT);
    builder.append(FileUtil.toSystemDependentName(path));
    if (!StringUtil.isEmpty(projectName) && !projectName.equals(GraphQLConfig.DEFAULT_PROJECT)) {
      builder.append(GraphQLConfigConstants.CONFIG_OVERRIDE_PROJECT_SEP);
      builder.append(projectName);
    }
    return builder.toString();
  }

  public static @Nullable GraphQLConfigOverridePath parseOverrideConfigComment(String str) {
    int fromIdx = str.indexOf(GraphQLConfigConstants.CONFIG_OVERRIDE_COMMENT);
    int prefixLength = GraphQLConfigConstants.CONFIG_OVERRIDE_COMMENT.length();

    if (fromIdx == -1) {
      fromIdx = str.indexOf(GraphQLConfigConstants.CONFIG_OVERRIDE_COMMENT_LEGACY);
      prefixLength = GraphQLConfigConstants.CONFIG_OVERRIDE_COMMENT_LEGACY.length();
    }

    if (fromIdx == -1) {
      return null;
    }
    String override = str.substring(fromIdx + prefixLength).trim();
    if (override.isEmpty()) {
      return null;
    }

    int projectSepIdx = override.lastIndexOf(GraphQLConfigConstants.CONFIG_OVERRIDE_PROJECT_SEP);
    if (projectSepIdx != -1) {
      String path = FileUtil.toSystemIndependentName(override.substring(0, projectSepIdx).trim());
      if (path.isEmpty()) {
        return null;
      }
      String projectName = override.substring(projectSepIdx + 1).trim();
      return new GraphQLConfigOverridePath(path, projectName.isEmpty() ? null : projectName);
    }
    else {
      return new GraphQLConfigOverridePath(FileUtil.toSystemIndependentName(override), null);
    }
  }

  public static void skipInTests(Runnable body) {
    if (!ApplicationManager.getApplication().isUnitTestMode()) {
      body.run();
    }
  }
}
