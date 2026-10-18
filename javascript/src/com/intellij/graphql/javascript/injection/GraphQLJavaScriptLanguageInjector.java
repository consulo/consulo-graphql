package com.intellij.graphql.javascript.injection;

import com.intellij.lang.jsgraphql.GraphQLLanguage;
import com.intellij.lang.jsgraphql.ide.injection.GraphQLInjectionFragment;
import consulo.annotation.access.RequiredReadAction;
import consulo.annotation.component.ExtensionImpl;
import consulo.javascript.ecmascript.psi.ES6StringTemplateExpression;
import consulo.language.inject.MultiHostInjector;
import consulo.language.inject.MultiHostRegistrar;
import consulo.language.psi.PsiElement;

import java.util.List;

@ExtensionImpl
public class GraphQLJavaScriptLanguageInjector implements MultiHostInjector {
  @Override
  @RequiredReadAction
  public void injectLanguages(MultiHostRegistrar registrar, PsiElement context) {
    if (!(context instanceof ES6StringTemplateExpression template)) {
      return;
    }
    if (!GraphQLJavaScriptInjectionUtils.isLanguageInjectionTarget(template)) {
      return;
    }

    List<GraphQLInjectionFragment> fragments = GraphQLJavaScriptInjectionUtils.getInjectionPlaces(template);
    if (fragments.isEmpty()) return;

    registrar.startInjecting(GraphQLLanguage.INSTANCE);
    for (GraphQLInjectionFragment fragment : fragments) {
      registrar.addPlace(fragment.getPrefix(), fragment.getSuffix(), template, fragment.getRange());
    }
    registrar.doneInjecting();
  }

  @Override
  public Class<? extends PsiElement> getElementClass() {
    return ES6StringTemplateExpression.class;
  }
}
