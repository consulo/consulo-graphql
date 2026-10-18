/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.resolve;

import com.intellij.lang.jsgraphql.psi.GraphQLElementTypes;
import com.intellij.lang.jsgraphql.psi.impl.GraphQLIdentifierImpl;
import consulo.annotation.component.ExtensionImpl;
import consulo.document.util.TextRange;
import consulo.language.impl.ast.Factory;
import consulo.language.impl.ast.LeafElement;
import consulo.language.impl.psi.SourceTreeToPsiMap;
import consulo.language.psi.AbstractElementManipulator;
import consulo.language.psi.PsiElement;
import consulo.language.util.IncorrectOperationException;

/**
 * Implements renaming of GraphQL identifiers
 */
@ExtensionImpl
public final class GraphQLIdentifierManipulator extends AbstractElementManipulator<GraphQLIdentifierImpl> {

  @Override
  public GraphQLIdentifierImpl handleContentChange(GraphQLIdentifierImpl element, TextRange range, String newContent)
    throws IncorrectOperationException {
    // replace the NAME leaf element inside the identifier
    final LeafElement renamedLeaf = Factory.createSingleLeafElement(GraphQLElementTypes.NAME, newContent, null, element.getManager());
    final PsiElement renamedPsiElement = SourceTreeToPsiMap.treeElementToPsi(renamedLeaf);
    if (renamedPsiElement != null) {
      element.getFirstChild().replace(renamedPsiElement);
    }
    return element;
  }

  @Override
  public Class<GraphQLIdentifierImpl> getElementClass() {
    return GraphQLIdentifierImpl.class;
  }
}
