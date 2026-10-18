package com.intellij.lang.jsgraphql.ide.completion;

import consulo.annotation.component.ExtensionImpl;
import consulo.language.editor.completion.lookup.CharFilter;
import consulo.language.editor.completion.lookup.Lookup;
import com.intellij.lang.jsgraphql.psi.GraphQLFile;
import consulo.language.psi.PsiFile;
import org.jspecify.annotations.Nullable;

@ExtensionImpl
public final class GraphQLCharFilter extends CharFilter {
  @Override
  public @Nullable Result acceptChar(char c, int prefixLength, Lookup lookup) {
    PsiFile file = lookup.getPsiFile();
    if (!(file instanceof GraphQLFile)) {
      return null;
    }

    // not to complete an object field from shown popup when a fragment spread is typed
    if (c == '.') {
      return Result.HIDE_LOOKUP;
    }

    return null;
  }
}
