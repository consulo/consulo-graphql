/*
 *  Copyright (c) 2019-present, Jim Kynde Meyer
 *  All rights reserved.
 *
 *  This source code is licensed under the MIT license found in the
 *  LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.injection;

import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ExtensionAPI;
import consulo.application.Application;
import consulo.language.psi.PsiElement;
import org.jspecify.annotations.Nullable;

@ExtensionAPI(ComponentScope.APPLICATION)
public interface GraphQLCommentBasedInjectionHelper {

  static @Nullable GraphQLCommentBasedInjectionHelper getInstance() {
    return Application.get().getExtensionPoint(GraphQLCommentBasedInjectionHelper.class).findFirstSafe(helper -> true);
  }

  /**
   * Gets whether the specified host element has a GraphQL injection based a language=GraphQL comment
   *
   * @param host the host to check
   * @return <code>true</code> if the host has an active GraphQL injection, <code>false</code> otherwise
   */
  boolean isGraphQLInjectedUsingComment(PsiElement host);
}
