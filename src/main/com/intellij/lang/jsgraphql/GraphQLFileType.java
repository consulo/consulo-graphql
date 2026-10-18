/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql;

import consulo.language.editor.scratch.ScratchUtil;
import com.intellij.lang.jsgraphql.icons.GraphQLIcons;
import consulo.language.file.LanguageFileType;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;
import consulo.localize.LocalizeValue;
import consulo.ui.image.Image;

public final class GraphQLFileType extends LanguageFileType {
  public static final GraphQLFileType INSTANCE = new GraphQLFileType();

  private GraphQLFileType() {
    super(GraphQLLanguage.INSTANCE);
  }

  @Override
  public String getId() {
    return GraphQLConstants.GraphQL;
  }

  @Override
  public LocalizeValue getDescription() {
    return LocalizeValue.of(GraphQLConstants.GraphQL);
  }

  @Override
  public String getDefaultExtension() {
    return "graphql";
  }

  @Override
  public Image getIcon() {
    return GraphQLIcons.FILE;
  }

  public static boolean isGraphQLScratchFile(@Nullable VirtualFile file) {
    if (file == null) {
      return false;
    }
    return ScratchUtil.isScratch(file) && file.getFileType() == INSTANCE;
  }

  public static boolean isGraphQLFile(@Nullable VirtualFile file) {
    if (file == null) {
      return false;
    }
    return file.getFileType() == INSTANCE;
  }
}
