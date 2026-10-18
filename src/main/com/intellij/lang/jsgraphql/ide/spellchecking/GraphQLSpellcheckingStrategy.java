package com.intellij.lang.jsgraphql.ide.spellchecking;

import com.intellij.lang.jsgraphql.GraphQLLanguage;
import com.intellij.lang.jsgraphql.psi.GraphQLStringLiteral;
import consulo.annotation.component.ExtensionImpl;
import consulo.application.dumb.DumbAware;
import consulo.language.Language;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiNameIdentifierOwner;
import consulo.language.spellcheker.SpellcheckingStrategy;
import consulo.language.spellcheker.tokenizer.Tokenizer;

@ExtensionImpl
public final class GraphQLSpellcheckingStrategy extends SpellcheckingStrategy implements DumbAware {
  @Override
  public Tokenizer getTokenizer(PsiElement element) {
    if (element.getParent() instanceof PsiNameIdentifierOwner) {
      return EMPTY_TOKENIZER;
    }
    if (element instanceof GraphQLStringLiteral) {
      return TEXT_TOKENIZER;
    }
    return super.getTokenizer(element);
  }

  @Override
  public Language getLanguage() {
    return GraphQLLanguage.INSTANCE;
  }
}
