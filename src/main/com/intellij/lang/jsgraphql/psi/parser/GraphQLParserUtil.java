package com.intellij.lang.jsgraphql.psi.parser;

import com.intellij.lang.jsgraphql.ide.injection.GraphQLInjectionUtils;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import com.intellij.lang.jsgraphql.psi.GraphQLElementTypes;
import consulo.language.ast.IElementType;
import consulo.language.ast.TokenType;
import consulo.language.impl.parser.GeneratedParserUtilBase;
import consulo.language.parser.PsiBuilder;
import consulo.language.parser.PsiBuilderUtil;
import consulo.util.lang.StringUtil;

public class GraphQLParserUtil extends GeneratedParserUtilBase {
  public static boolean parseNameIfNotPlaceholder(PsiBuilder b, int level) {
    if (!recursion_guard_(b, level, "parseNameIfNotPlaceholder")) return false;
    if (b.getTokenType() != GraphQLElementTypes.NAME) return false;
    String tokenText = b.getTokenText();
    if (tokenText != null && !tokenText.startsWith(GraphQLInjectionUtils.GRAPHQL_EXTERNAL_FRAGMENT)) {
      b.advanceLexer();
      return true;
    }
    return false;
  }

  public static boolean consumePlaceholderWithError(PsiBuilder b, int level) {
    if (!recursion_guard_(b, level, "consumePlaceholderWithError")) return false;

    PsiBuilder.Marker marker = b.mark();
    boolean result = false;
    String tokenText = b.getTokenText();
    if (b.getTokenType() == GraphQLElementTypes.NAME &&
        tokenText != null && tokenText.startsWith(GraphQLInjectionUtils.GRAPHQL_EXTERNAL_FRAGMENT)) {
      result = true;
      b.advanceLexer();
      marker.error(GraphQLLocalize.graphqlParsingErrorInjectionPlaceholder());
    }
    else {
      marker.rollbackTo();
    }

    return result;
  }

  public static boolean isNewLine(PsiBuilder b, int level) {
    IElementType prevTokenType = b.rawLookup(-1);
    if (prevTokenType == null) {
      return true;
    }
    return prevTokenType == TokenType.WHITE_SPACE &&
           StringUtil.contains(PsiBuilderUtil.rawTokenText(b, -1), "\n");
  }
}
