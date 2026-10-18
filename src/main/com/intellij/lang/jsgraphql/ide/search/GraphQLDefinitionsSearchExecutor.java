/*
 *  Copyright (c) 2015-present, Jim Kynde Meyer
 *  All rights reserved.
 *
 *  This source code is licensed under the MIT license found in the
 *  LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.search;

import com.intellij.lang.jsgraphql.psi.GraphQLIdentifier;
import com.intellij.lang.jsgraphql.psi.GraphQLImplementsInterfaces;
import com.intellij.lang.jsgraphql.psi.GraphQLInterfaceTypeDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLObjectTypeDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLObjectTypeExtensionDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLTypeName;
import com.intellij.lang.jsgraphql.psi.GraphQLTypeNameDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLTypeSystemDefinition;
import consulo.annotation.access.RequiredReadAction;
import consulo.annotation.component.ExtensionImpl;
import consulo.application.ReadAction;
import consulo.application.progress.ProgressManager;
import consulo.language.psi.PsiElement;
import consulo.language.psi.search.DefinitionsScopedSearch;
import consulo.language.psi.search.DefinitionsScopedSearchExecutor;
import consulo.language.psi.util.PsiTreeUtil;

import java.util.function.Predicate;

/**
 * Provides a list of 'type' implementations for an 'interface' definition
 */
@ExtensionImpl
public final class GraphQLDefinitionsSearchExecutor implements DefinitionsScopedSearchExecutor {

  @Override
  public boolean execute(DefinitionsScopedSearch.SearchParameters queryParameters, Predicate<? super PsiElement> consumer) {
    ReadAction.compute(() -> GraphQLDefinitionsSearchExecutor.doExecute(queryParameters.getElement(), consumer));
    return true;
  }

  @RequiredReadAction
  private static boolean doExecute(PsiElement sourceElement, final Predicate<? super PsiElement> consumer) {

    if (sourceElement instanceof GraphQLIdentifier && sourceElement.getParent() instanceof GraphQLTypeNameDefinition) {
      final GraphQLInterfaceTypeDefinition interfaceTypeDefinition =
        PsiTreeUtil.getParentOfType(sourceElement, GraphQLInterfaceTypeDefinition.class);
      if (interfaceTypeDefinition != null) {
        GraphQLPsiSearchHelper.getInstance(sourceElement.getProject())
          .processNamedElements(sourceElement, sourceElement.getText(), namedElement -> {
            ProgressManager.checkCanceled();
            if (namedElement instanceof GraphQLIdentifier &&
                PsiTreeUtil.getParentOfType(namedElement, GraphQLImplementsInterfaces.class) != null) {
              final GraphQLTypeSystemDefinition typeSystemDefinition =
                PsiTreeUtil.getParentOfType(namedElement, GraphQLObjectTypeDefinition.class, GraphQLObjectTypeExtensionDefinition.class);
              if (typeSystemDefinition instanceof GraphQLObjectTypeDefinition) {
                final GraphQLTypeNameDefinition typeNameDefinition =
                  ((GraphQLObjectTypeDefinition)typeSystemDefinition).getTypeNameDefinition();
                if (typeNameDefinition != null) {
                  consumer.test(typeNameDefinition.getNameIdentifier());
                }
              }
              else if (typeSystemDefinition instanceof GraphQLObjectTypeExtensionDefinition) {
                final GraphQLTypeName typeName = ((GraphQLObjectTypeExtensionDefinition)typeSystemDefinition).getTypeName();
                if (typeName != null) {
                  consumer.test(typeName.getNameIdentifier());
                }
              }
            }
            // continue looking for all implementing types
            return true;
          });
      }
    }

    // execute result
    return true;
  }
}
