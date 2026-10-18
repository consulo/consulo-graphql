/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.psi.impl;

import com.intellij.lang.jsgraphql.psi.GraphQLElementTypes;
import com.intellij.lang.jsgraphql.psi.GraphQLIdentifier;
import com.intellij.lang.jsgraphql.psi.GraphQLNamedElement;
import consulo.language.ast.ASTNode;
import consulo.language.impl.ast.Factory;
import consulo.language.impl.ast.LeafElement;
import consulo.language.impl.psi.SourceTreeToPsiMap;
import consulo.language.psi.PsiElement;
import consulo.language.util.IncorrectOperationException;
import org.jspecify.annotations.Nullable;

public abstract class GraphQLNamedElementImpl extends GraphQLElementImpl implements GraphQLNamedElement {
  public GraphQLNamedElementImpl(ASTNode node) {
    super(node);
  }

  @Override
  public @Nullable String getName() {
    PsiElement identifier = getNameIdentifier();
    if (identifier == null) return null;

    ASTNode identifierNode = identifier.getNode();
    if (identifierNode == null) return null;

    return identifierNode.getText();
  }

  @Override
  public PsiElement setName(String newName) throws IncorrectOperationException {
    final GraphQLIdentifier nameIdentifier = getNameIdentifier();
    if (nameIdentifier != null) {
      final LeafElement renamedLeaf = Factory.createSingleLeafElement(GraphQLElementTypes.NAME, newName, null, nameIdentifier.getManager());
      final PsiElement renamedPsiElement = SourceTreeToPsiMap.treeElementToPsi(renamedLeaf);
      if (renamedPsiElement != null) {
        nameIdentifier.getFirstChild().replace(renamedPsiElement);
      }
    }
    return this;
  }
}
