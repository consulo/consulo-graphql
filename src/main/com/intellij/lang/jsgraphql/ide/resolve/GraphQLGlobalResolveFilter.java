package com.intellij.lang.jsgraphql.ide.resolve;

import consulo.annotation.access.RequiredReadAction;
import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ExtensionAPI;
import consulo.application.Application;
import consulo.language.psi.PsiFile;

@ExtensionAPI(ComponentScope.APPLICATION)
public interface GraphQLGlobalResolveFilter {
  @RequiredReadAction
  static boolean isGlobalResolveForcedFor(PsiFile context) {
    return Application.get().getExtensionPoint(GraphQLGlobalResolveFilter.class).anyMatchSafe(it -> it.isGlobalResolveFor(context));
  }

  @RequiredReadAction
  boolean isGlobalResolveFor(PsiFile file);
}
