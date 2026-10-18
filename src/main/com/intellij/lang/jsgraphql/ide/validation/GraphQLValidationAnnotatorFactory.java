package com.intellij.lang.jsgraphql.ide.validation;

import com.intellij.lang.jsgraphql.GraphQLLanguage;
import consulo.annotation.component.ExtensionImpl;
import consulo.language.Language;
import consulo.language.editor.annotation.Annotator;
import consulo.language.editor.annotation.AnnotatorFactory;

@ExtensionImpl
public final class GraphQLValidationAnnotatorFactory implements AnnotatorFactory {
  @Override
  public Annotator createAnnotator() {
    return new GraphQLValidationAnnotator();
  }

  @Override
  public Language getLanguage() {
    return GraphQLLanguage.INSTANCE;
  }
}
