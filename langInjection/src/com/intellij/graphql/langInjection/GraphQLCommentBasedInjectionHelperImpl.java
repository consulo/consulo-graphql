/*
 *  Copyright (c) 2019-present, Jim Kynde Meyer
 *  All rights reserved.
 *
 *  This source code is licensed under the MIT license found in the
 *  LICENSE file in the root directory of this source tree.
 */
package com.intellij.graphql.langInjection;

import com.intellij.lang.jsgraphql.GraphQLLanguage;
import com.intellij.lang.jsgraphql.ide.injection.GraphQLCommentBasedInjectionHelper;
import consulo.annotation.access.RequiredReadAction;
import consulo.annotation.component.ExtensionImpl;
import consulo.language.inject.advanced.BaseInjection;
import consulo.language.inject.advanced.InjectorUtils;
import consulo.language.psi.PsiElement;
import consulo.util.lang.ref.SimpleReference;

/**
 * Detects manual GraphQL injections using IntelliLang <code>language=GraphQL</code> injection comments.
 */
@ExtensionImpl
public final class GraphQLCommentBasedInjectionHelperImpl implements GraphQLCommentBasedInjectionHelper {

  @Override
  @RequiredReadAction
  public boolean isGraphQLInjectedUsingComment(PsiElement host) {
    final BaseInjection injectionData =
      InjectorUtils.findCommentInjection(host, GraphQLLanguage.INSTANCE.getID(), SimpleReference.create());
    if (injectionData == null) {
      return false;
    }
    return GraphQLLanguage.INSTANCE.getID().equals(injectionData.getInjectedLanguageId());
  }
}
