package com.intellij.lang.jsgraphql.ide.highlighting;

import com.intellij.lang.jsgraphql.psi.GraphQLFile;
import consulo.annotation.component.ExtensionImpl;
import consulo.document.DocumentWindow;
import consulo.document.util.TextRange;
import consulo.language.editor.rawHighlight.HighlightInfo;
import consulo.language.editor.rawHighlight.HighlightInfoFilter;
import consulo.language.inject.InjectedLanguageManager;
import consulo.language.psi.PsiFile;
import org.jspecify.annotations.Nullable;

import java.util.List;

@ExtensionImpl
public final class GraphQLInjectionHighlightInfoFilter implements HighlightInfoFilter {
  @Override
  public boolean accept(HighlightInfo highlightInfo, @Nullable PsiFile psiFile) {
    if (psiFile instanceof GraphQLFile && psiFile.getFileDocument() instanceof DocumentWindow) {
      TextRange infoRange = TextRange.create(highlightInfo);
      InjectedLanguageManager injectedLanguageManager = InjectedLanguageManager.getInstance(psiFile.getProject());
      List<TextRange> fragments = injectedLanguageManager.intersectWithAllEditableFragments(psiFile, infoRange);
      if (!fragments.isEmpty() && fragments.stream().allMatch(TextRange::isEmpty)) {
        return false;
      }
    }
    return true;
  }
}
