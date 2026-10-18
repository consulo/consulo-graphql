/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.psi.impl;

import consulo.language.impl.psi.ASTWrapperPsiElement;
import consulo.language.ast.ASTNode;
import com.intellij.lang.jsgraphql.ide.resolve.GraphQLScopeProvider;
import com.intellij.lang.jsgraphql.psi.GraphQLElement;
import com.intellij.lang.jsgraphql.psi.GraphQLPsiUtil;
import consulo.language.psi.PsiElement;
import consulo.language.psi.scope.GlobalSearchScope;
import consulo.content.scope.SearchScope;

public abstract class GraphQLElementImpl extends ASTWrapperPsiElement implements GraphQLElement {
  public GraphQLElementImpl(ASTNode node) {
    super(node);
  }

  @Override
  public PsiElement getNavigationElement() {
    return GraphQLPsiUtil.skipDeclarationDescription(this);
  }

  @Override
  public SearchScope getUseScope() {
    return GraphQLScopeProvider.getInstance(getProject()).getResolveScope(this);
  }

  @Override
  public GlobalSearchScope getResolveScope() {
    return GraphQLScopeProvider.getInstance(getProject()).getResolveScope(this);
  }
}
