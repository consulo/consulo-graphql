package com.intellij.lang.jsgraphql.ide.validation;

import consulo.annotation.component.ExtensionImpl;
import consulo.language.editor.ChangeLocalityDetector;
import consulo.language.editor.inspection.SuppressionUtil;
import com.intellij.lang.jsgraphql.GraphQLLanguage;
import consulo.language.psi.PsiComment;
import consulo.language.psi.PsiElement;
import org.jspecify.annotations.Nullable;

@ExtensionImpl
public final class GraphQLChangeLocalityDetector implements ChangeLocalityDetector {
  @Override
  public @Nullable PsiElement getChangeHighlightingDirtyScopeFor(PsiElement changedElement) {
    if (!changedElement.getLanguage().is(GraphQLLanguage.INSTANCE)) {
      return null;
    }

    // force the annotators to revalidate the entire file, otherwise they will only run on the modified PsiComment
    if (changedElement instanceof PsiComment && changedElement.getText().contains(SuppressionUtil.SUPPRESS_INSPECTIONS_TAG_NAME)) {
      return changedElement.getContainingFile();
    }
    return null;
  }
}
