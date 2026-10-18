package com.intellij.lang.jsgraphql.psi;

import com.intellij.lang.jsgraphql.ide.injection.GraphQLInjectedLanguage;
import com.intellij.lang.jsgraphql.types.parser.StringValueParsing;
import consulo.language.inject.InjectedLanguageManager;
import consulo.language.psi.PsiElement;
import consulo.util.lang.StringUtil;

public final class GraphQLPsiImplUtil {
  private GraphQLPsiImplUtil() {
  }

  public static String getValueAsString(GraphQLStringValue stringValue) {
    GraphQLStringLiteral stringLiteral = stringValue.getStringLiteral();
    String text = stringLiteral.getText();
    boolean multiLine = text.startsWith("\"\"\"");
    if (multiLine) {
      return StringValueParsing.parseTripleQuotedString(text);
    }
    else {
      return StringValueParsing.parseSingleQuotedString(text);
    }
  }

  public static String getContent(GraphQLDescription description) {
    String content = description.getText();

    PsiElement injectionHost = InjectedLanguageManager.getInstance(description.getProject()).getInjectionHost(description);
    GraphQLInjectedLanguage injectedLanguage = injectionHost != null ? GraphQLInjectedLanguage.forElement(injectionHost) : null;
    if (injectedLanguage != null) {
      String escaped = injectedLanguage.escapeHostElements(content);
      if (!StringUtil.isEmpty(escaped)) {
        content = escaped;
      }
    }

    if (isMultiLine(description)) {
      return StringValueParsing.parseTripleQuotedString(content);
    }
    else {
      return StringValueParsing.parseSingleQuotedString(content);
    }
  }

  public static boolean isMultiLine(GraphQLDescription description) {
    return description.getFirstChild() instanceof GraphQLBlockString;
  }
}
