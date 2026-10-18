package com.intellij.lang.jsgraphql.psi;

import com.intellij.lang.jsgraphql.GraphQLLanguage;
import consulo.annotation.component.ExtensionImpl;
import consulo.language.Language;
import consulo.language.file.FileViewProvider;
import consulo.language.file.LanguageFileViewProviderFactory;
import consulo.language.impl.file.SingleRootFileViewProvider;
import consulo.language.psi.PsiManager;
import consulo.virtualFileSystem.VirtualFile;

@ExtensionImpl
public final class GraphQLFileViewProviderFactory implements LanguageFileViewProviderFactory {
  @Override
  public FileViewProvider createFileViewProvider(VirtualFile file,
                                                 Language language,
                                                 PsiManager manager,
                                                 boolean eventSystemEnabled) {
    if (!SingleRootFileViewProvider.isTooLargeForContentLoading(file)) {
      // GraphQL schema files are expected to be huge unfortunately
      SingleRootFileViewProvider.doNotCheckFileSizeLimit(file);
    }
    return new SingleRootFileViewProvider(manager, file, eventSystemEnabled);
  }

  @Override
  public Language getLanguage() {
    return GraphQLLanguage.INSTANCE;
  }
}
