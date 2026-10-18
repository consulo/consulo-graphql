package com.intellij.lang.jsgraphql.ide.injection;

import com.intellij.lang.jsgraphql.GraphQLLanguage;
import consulo.language.inject.InjectedLanguageManager;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiElementVisitor;
import consulo.language.psi.PsiFile;
import consulo.language.psi.PsiFileFactory;
import consulo.language.psi.PsiLanguageInjectionHost;
import consulo.util.dataholder.Key;

public final class GraphQLInjectionUtils {
  public static final Key<Boolean> GRAPHQL_INJECTION_KEY = Key.create("graphql.injection");

  public static final String GRAPHQL_EXTERNAL_FRAGMENT = "EXTERNAL_FRAGMENT";

  private GraphQLInjectionUtils() {
  }

  public static boolean isInjectedElement(PsiElement element) {
    PsiFile file = element.getContainingFile();
    if (file == null) {
      return false;
    }
    if (GRAPHQL_INJECTION_KEY.get(file, false)) {
      return true;
    }
    return file.getLanguage() == GraphQLLanguage.INSTANCE && InjectedLanguageManager.getInstance(file.getProject()).isInjectedFragment(file);
  }

  public static boolean isTemplatePlaceholder(PsiElement element) {
    return element.getText().startsWith(GRAPHQL_EXTERNAL_FRAGMENT); // TODO: improve
  }

  public static String createPlaceholderName(int index) {
    return GRAPHQL_EXTERNAL_FRAGMENT + "_" + index;
  }

  /**
   * Should be used during indexing since {@link consulo.language.inject.InjectedLanguageManager#enumerateEx}
   * doesn't work consistently with non-physical PSI.
   * In all other cases {@link consulo.language.inject.InjectedLanguageManager} must be used instead.
   *
   * @return {@code true} if an injection is expected in the current context, no matter if it's correctly injected or not.
   */
  public static boolean visitInjectionAsRawText(PsiLanguageInjectionHost host, PsiElementVisitor visitor) {
    GraphQLInjectedLanguage injectedLanguage = GraphQLInjectedLanguage.forElement(host);
    if (injectedLanguage != null && injectedLanguage.isLanguageInjectionTarget(host)) {
      String injectedText = injectedLanguage.getInjectedTextForIndexing(host);
      if (injectedText != null) {
        PsiFileFactory psiFileFactory = PsiFileFactory.getInstance(host.getProject());
        PsiFile injectedFile = psiFileFactory
          .createFileFromText("injected.graphql", GraphQLLanguage.INSTANCE, injectedText, false, true);
        injectedFile.accept(visitor);
      }
      return true;
    }
    return false;
  }
}
