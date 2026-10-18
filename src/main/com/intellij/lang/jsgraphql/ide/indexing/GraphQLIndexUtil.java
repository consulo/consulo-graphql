package com.intellij.lang.jsgraphql.ide.indexing;

import com.intellij.json.JsonFileType;
import com.intellij.lang.jsgraphql.GraphQLFileType;
import consulo.virtualFileSystem.fileType.FileType;

import java.util.Collection;
import java.util.Set;

public final class GraphQLIndexUtil {
  public static final int INDEX_BASE_VERSION = 4;

  public static final Collection<FileType> FILE_TYPES_WITH_IGNORED_SIZE_LIMIT = Set.of(GraphQLFileType.INSTANCE, JsonFileType.INSTANCE);

  private GraphQLIndexUtil() {
  }
}
