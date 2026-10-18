package com.intellij.lang.jsgraphql.ide.search;

import com.intellij.lang.jsgraphql.GraphQLUtil;
import com.intellij.lang.jsgraphql.ide.injection.GraphQLFileTypeContributor;
import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ServiceAPI;
import consulo.annotation.component.ServiceImpl;
import consulo.application.Application;
import consulo.component.extension.ExtensionPointCacheKey;
import consulo.disposer.Disposable;
import consulo.language.file.LanguageFileType;
import consulo.virtualFileSystem.VirtualFile;
import consulo.virtualFileSystem.fileType.FileType;
import jakarta.inject.Singleton;

import java.util.Collection;

@ServiceAPI(ComponentScope.APPLICATION)
@ServiceImpl
@Singleton
public final class GraphQLFileTypesProvider implements Disposable {
  private static final ExtensionPointCacheKey<GraphQLFileTypeContributor, Collection<FileType>> CONTRIBUTED_FILE_TYPES =
    ExtensionPointCacheKey.create("GraphQLFileTypesProvider.contributedFileTypes", walker -> GraphQLFileTypeContributor.getAllFileTypes());

  public static GraphQLFileTypesProvider getService() {
    return Application.get().getInstance(GraphQLFileTypesProvider.class);
  }

  public boolean isAcceptedFile(VirtualFile file) {
    FileType fileType = file.getFileType();
    if (getContributedFileTypes().contains(fileType)) {
      return true;
    }

    LanguageFileType languageFileType = GraphQLUtil.asSafely(fileType, LanguageFileType.class);
    return languageFileType != null && languageFileType.getLanguage().isKindOf("HTML");
  }

  private Collection<FileType> getContributedFileTypes() {
    return Application.get().getExtensionPoint(GraphQLFileTypeContributor.class).getOrBuildCache(CONTRIBUTED_FILE_TYPES);
  }

  @Override
  public void dispose() {
  }
}
