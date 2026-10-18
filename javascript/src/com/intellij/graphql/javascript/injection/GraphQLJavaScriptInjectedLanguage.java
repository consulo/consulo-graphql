package com.intellij.graphql.javascript.injection;

import com.intellij.lang.javascript.psi.JSElement;
import com.intellij.lang.jsgraphql.ide.injection.GraphQLInjectedLanguage;
import com.intellij.lang.jsgraphql.ide.injection.GraphQLInjectionFragment;
import consulo.annotation.access.RequiredReadAction;
import consulo.annotation.component.ExtensionImpl;
import consulo.javascript.ecmascript.psi.ES6StringTemplateExpression;
import consulo.language.psi.PsiElement;
import org.jspecify.annotations.Nullable;

@ExtensionImpl
public class GraphQLJavaScriptInjectedLanguage implements GraphQLInjectedLanguage {
  @Override
  public boolean accepts(PsiElement host) {
    return host instanceof JSElement;
  }

  @Override
  @RequiredReadAction
  public boolean isLanguageInjectionTarget(@Nullable PsiElement host) {
    return GraphQLJavaScriptInjectionUtils.isLanguageInjectionTarget(host);
  }

  @Override
  public @Nullable String escapeHostElements(@Nullable String rawText) {
    if (rawText != null && rawText.contains("\\`")) {
      // replace escaped backticks in template literals with a whitespace and the backtick to preserve token
      // positions for error mappings etc.
      return rawText.replace("\\`", " `");
    }
    else {
      return rawText;
    }
  }

  @Override
  @RequiredReadAction
  public @Nullable String getInjectedTextForIndexing(PsiElement host) {
    if (!(host instanceof ES6StringTemplateExpression template)) {
      return null;
    }

    String templateText = template.getText();
    StringBuilder result = new StringBuilder();
    for (GraphQLInjectionFragment fragment : GraphQLJavaScriptInjectionUtils.getInjectionPlaces(template)) {
      if (fragment.getPrefix() != null) {
        result.append(fragment.getPrefix());
      }
      result.append(fragment.getRange().substring(templateText));
      if (fragment.getSuffix() != null) {
        result.append(fragment.getSuffix());
      }
    }
    return result.toString();
  }
}
