package com.intellij.lang.jsgraphql.ide.resolve.scope;

import com.intellij.lang.jsgraphql.ide.search.GraphQLFileTypesProvider;
import consulo.language.psi.scope.DelegatingGlobalSearchScope;
import consulo.language.psi.scope.GlobalSearchScope;
import consulo.virtualFileSystem.VirtualFile;

public final class GraphQLRestrictedFileTypesScope extends DelegatingGlobalSearchScope {
  private final GraphQLFileTypesProvider typesProvider = GraphQLFileTypesProvider.getService();

  public GraphQLRestrictedFileTypesScope(GlobalSearchScope baseScope) {
    super(baseScope);
  }

  @Override
  public boolean contains(VirtualFile file) {
    return super.contains(file) && typesProvider.isAcceptedFile(file);
  }
}
