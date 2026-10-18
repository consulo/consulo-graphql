/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.injection;

import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ExtensionAPI;
import consulo.application.Application;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiLanguageInjectionHost;
import org.jspecify.annotations.Nullable;

@ExtensionAPI(ComponentScope.APPLICATION)
public interface GraphQLInjectedLanguage {
  static @Nullable GraphQLInjectedLanguage forElement(PsiElement host) {
    if (!(host instanceof PsiLanguageInjectionHost injectionHost) || !injectionHost.isValidHost()) return null;
    return Application.get().getExtensionPoint(GraphQLInjectedLanguage.class).findFirstSafe(it -> it.accepts(host));
  }

  boolean accepts(PsiElement host);

  /**
   * Gets whether the specified host is a target for GraphQL Injection.
   */
  boolean isLanguageInjectionTarget(@Nullable PsiElement host);

  /**
   * Inline-replaces the use of escaped string quotes which delimit GraphQL injections, e.g. an escaped backtick '\`'.
   * in JavaScript tagged template literals, such that the injected GraphQL text represents valid GraphQL.
   *
   * @param rawText the raw injected GraphQL text to escape
   * @return the text with injection-delimiting escaped while preserving text length and token positions, e.g. '\`' becomes ' `'
   */
  @Nullable
  String escapeHostElements(@Nullable String rawText);

  @Nullable
  String getInjectedTextForIndexing(PsiElement host);
}
