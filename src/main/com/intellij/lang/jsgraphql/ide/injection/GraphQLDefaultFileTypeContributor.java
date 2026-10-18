package com.intellij.lang.jsgraphql.ide.injection;

import com.intellij.json.JsonFileType;
import com.intellij.lang.jsgraphql.GraphQLFileType;
import consulo.annotation.component.ExtensionImpl;
import consulo.virtualFileSystem.fileType.FileType;
import consulo.virtualFileSystem.fileType.FileTypeRegistry;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

@ExtensionImpl
public final class GraphQLDefaultFileTypeContributor implements GraphQLFileTypeContributor {
  private static final String HTML_FILE_TYPE_ID = "HTML";

  @Override
  public Collection<FileType> getFileTypes() {
    Set<FileType> fileTypes = new LinkedHashSet<>();
    fileTypes.add(GraphQLFileType.INSTANCE);
    fileTypes.add(JsonFileType.INSTANCE);
    FileType htmlFileType = FileTypeRegistry.getInstance().findFileTypeByName(HTML_FILE_TYPE_ID);
    if (htmlFileType != null && HTML_FILE_TYPE_ID.equals(htmlFileType.getId())) {
      fileTypes.add(htmlFileType);
    }
    return fileTypes;
  }
}
