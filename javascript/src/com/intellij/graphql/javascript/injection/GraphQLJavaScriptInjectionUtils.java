/*
 *  Copyright (c) 2015-present, Jim Kynde Meyer
 *  All rights reserved.
 *
 *  This source code is licensed under the MIT license found in the
 *  LICENSE file in the root directory of this source tree.
 */
package com.intellij.graphql.javascript.injection;

import com.intellij.lang.javascript.JSTokenTypes;
import com.intellij.lang.javascript.psi.JSArgumentList;
import com.intellij.lang.javascript.psi.JSCallExpression;
import com.intellij.lang.javascript.psi.JSExpression;
import com.intellij.lang.javascript.psi.JSLiteralExpression;
import com.intellij.lang.javascript.psi.JSReferenceExpression;
import com.intellij.lang.jsgraphql.ide.injection.GraphQLCommentBasedInjectionHelper;
import com.intellij.lang.jsgraphql.ide.injection.GraphQLInjectionFragment;
import com.intellij.lang.jsgraphql.ide.injection.GraphQLInjectionUtils;
import consulo.annotation.access.RequiredReadAction;
import consulo.document.util.TextRange;
import consulo.javascript.ecmascript.psi.ES6StringTemplateExpression;
import consulo.javascript.ecmascript.psi.ES6TaggedTemplateExpression;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiUtilCore;
import consulo.language.psi.util.PsiTreeUtil;
import consulo.util.lang.CharArrayUtil;
import consulo.util.lang.StringUtil;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

public final class GraphQLJavaScriptInjectionUtils {
  private static final String GRAPHQL_EOL_COMMENT = "#graphql";

  // Min length for injection - `#graphql`
  private static final int GRAPHQL_EOL_COMMENT_MIN_TEMPLATE_LENGTH = 10;

  private static final Pattern GRAPHQL_C_STYLE_COMMENT_PATTERN = Pattern.compile("/\\*\\s*GraphQL\\s*\\*/");

  private static final String RELAY_QL_TEMPLATE_TAG = "Relay.QL";
  private static final String GRAPHQL_TEMPLATE_TAG = "graphql";
  private static final String GRAPHQL_EXPERIMENTAL_TEMPLATE_TAG = "graphql.experimental";
  private static final String GQL_TEMPLATE_TAG = "gql";
  private static final String APOLLO_GQL_TEMPLATE_TAG = "Apollo.gql";

  private static final Set<String> CALL_ARGUMENT_FUNCTION_NAMES = Set.of(GRAPHQL_TEMPLATE_TAG, GQL_TEMPLATE_TAG);

  private static final Set<String> SUPPORTED_TAG_NAMES = Set.of(
    RELAY_QL_TEMPLATE_TAG,
    GRAPHQL_TEMPLATE_TAG,
    GRAPHQL_EXPERIMENTAL_TEMPLATE_TAG,
    GQL_TEMPLATE_TAG,
    APOLLO_GQL_TEMPLATE_TAG
  );

  private GraphQLJavaScriptInjectionUtils() {
  }

  @RequiredReadAction
  public static boolean isLanguageInjectionTarget(@Nullable PsiElement host) {
    if (!(host instanceof ES6StringTemplateExpression template)) {
      return false;
    }

    // gql``, Relay.QL``, etc
    if (isInjectedUsingTemplateTag(template)) {
      return true;
    }

    if (isInjectedInCallArgument(template)) {
      return true;
    }

    // built-in "language=GraphQL" injection comments
    if (isInjectedUsingBuiltInComments(template)) {
      return true;
    }

    // /* GraphQL */
    if (isInjectedUsingCStyleComment(template)) {
      return true;
    }

    // # graphql
    return isInjectedUsingCommentInside(template.getText());
  }

  private static boolean isInjectedUsingBuiltInComments(PsiElement host) {
    GraphQLCommentBasedInjectionHelper commentBasedInjectionHelper = GraphQLCommentBasedInjectionHelper.getInstance();
    return commentBasedInjectionHelper != null && commentBasedInjectionHelper.isGraphQLInjectedUsingComment(host);
  }

  @RequiredReadAction
  private static boolean isInjectedUsingTemplateTag(ES6StringTemplateExpression template) {
    if (!(template.getParent() instanceof ES6TaggedTemplateExpression)) {
      return false;
    }

    // check if we're a graphql tagged template
    JSReferenceExpression tagExpression = PsiTreeUtil.getPrevSiblingOfType(template, JSReferenceExpression.class);
    if (tagExpression == null) {
      return false;
    }

    String tagText = tagExpression.getText();
    if (SUPPORTED_TAG_NAMES.contains(tagText)) {
      return true;
    }

    String builderTailName = tagExpression.getReferencedName();
    // a builder pattern that ends in a tagged template, e.g. someQueryAPI.graphql``
    return builderTailName != null && SUPPORTED_TAG_NAMES.contains(builderTailName);
  }

  @RequiredReadAction
  private static boolean isInjectedInCallArgument(ES6StringTemplateExpression template) {
    PsiElement expr = template.getParent() instanceof ES6TaggedTemplateExpression tagged ? tagged : template;
    if (!(expr.getParent() instanceof JSArgumentList argumentList)) {
      return false;
    }

    JSExpression[] arguments = argumentList.getArguments();
    if (arguments.length == 0 || arguments[0] != expr) {
      return false;
    }

    PsiElement callee = argumentList.getParent() instanceof JSCallExpression call
      ? call.getMethodExpression()
      : PsiTreeUtil.skipWhitespacesBackward(argumentList);
    return callee instanceof JSReferenceExpression reference && CALL_ARGUMENT_FUNCTION_NAMES.contains(reference.getReferencedName());
  }

  /**
   * Checks a case when the possible injection contains a EOL comment "# graphql".
   */
  private static boolean isInjectedUsingCommentInside(String text) {
    int length = text.length();
    if (length < GRAPHQL_EOL_COMMENT_MIN_TEMPLATE_LENGTH) return false;

    int offset = 0;
    if (!StringUtil.isChar(text, offset++, '`')) return false;
    offset = CharArrayUtil.shiftForward(text, offset, " \n");
    if (offset >= length) return false;
    return text.startsWith(GRAPHQL_EOL_COMMENT, offset);
  }

  @RequiredReadAction
  private static boolean isInjectedUsingCStyleComment(ES6StringTemplateExpression template) {
    PsiElement anchor = template;

    if (anchor.getParent() instanceof ES6TaggedTemplateExpression) {
      anchor = anchor.getParent();
    }

    PsiElement element = PsiTreeUtil.skipWhitespacesBackward(anchor);
    if (element == null || PsiUtilCore.getElementType(element) != JSTokenTypes.C_STYLE_COMMENT) {
      return false;
    }

    return GRAPHQL_C_STYLE_COMMENT_PATTERN.matcher(element.getText()).matches();
  }

  @RequiredReadAction
  static List<GraphQLInjectionFragment> getInjectionPlaces(ES6StringTemplateExpression context) {
    TextRange[] ranges = context.getStringRangesWithEmpty();
    JSExpression[] arguments = context.getArguments();

    // `${}` and ``
    if (ranges.length <= 2 && allEmpty(ranges)) {
      return List.of();
    }

    List<GraphQLInjectionFragment> fragments = new ArrayList<>(ranges.length);
    for (int i = 0; i < ranges.length; i++) {
      JSExpression argument = i < arguments.length ? arguments[i] : null;
      fragments.add(new GraphQLInjectionFragment(null, getArgumentPlaceholder(argument, i), ranges[i]));
    }
    return fragments;
  }

  private static boolean allEmpty(TextRange[] ranges) {
    for (TextRange range : ranges) {
      if (!range.isEmpty()) {
        return false;
      }
    }
    return true;
  }

  @RequiredReadAction
  private static @Nullable String getArgumentPlaceholder(@Nullable JSExpression argument, int index) {
    if (argument == null) return null;

    if (argument instanceof JSLiteralExpression) {
      return StringUtil.unquoteString(argument.getText());
    }

    return GraphQLInjectionUtils.createPlaceholderName(index);
  }
}
