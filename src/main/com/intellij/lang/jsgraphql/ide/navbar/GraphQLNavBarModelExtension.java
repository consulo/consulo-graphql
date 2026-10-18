/*
 *  Copyright (c) 2015-present, Jim Kynde Meyer
 *  All rights reserved.
 *
 *  This source code is licensed under the MIT license found in the
 *  LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.navbar;

import com.intellij.lang.jsgraphql.GraphQLLanguage;
import com.intellij.lang.jsgraphql.psi.GraphQLArgumentsDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLElement;
import com.intellij.lang.jsgraphql.psi.GraphQLFieldsDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLFile;
import com.intellij.lang.jsgraphql.psi.GraphQLInlineFragment;
import com.intellij.lang.jsgraphql.psi.GraphQLNamedElement;
import com.intellij.lang.jsgraphql.psi.GraphQLObjectTypeDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLScalarTypeDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLSelectionSetOperationDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLTypeCondition;
import com.intellij.lang.jsgraphql.psi.GraphQLTypeNameDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLTypedOperationDefinition;
import consulo.annotation.access.RequiredReadAction;
import consulo.annotation.component.ExtensionImpl;
import consulo.dataContext.DataContext;
import consulo.language.Language;
import consulo.language.editor.ui.navigationBar.StructureAwareNavBarModelExtension;
import consulo.language.icon.IconDescriptorUpdaters;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiNameIdentifierOwner;
import consulo.ui.image.Image;
import org.jspecify.annotations.Nullable;

/**
 * Adds GraphQL structure elements (operations, fragments, types, fields, ...) to the navigation bar.
 *
 * @see com.intellij.lang.jsgraphql.ide.structureView.GraphQLStructureViewTreeElement
 */
@ExtensionImpl
public final class GraphQLNavBarModelExtension extends StructureAwareNavBarModelExtension {
  @Override
  protected Language getLanguage() {
    return GraphQLLanguage.INSTANCE;
  }

  @Override
  @RequiredReadAction
  public @Nullable Image getIcon(Object object) {
    if (object instanceof GraphQLElement element) {
      return IconDescriptorUpdaters.getIcon(element, 0);
    }
    return null;
  }

  @SuppressWarnings("HardCodedStringLiteral")
  @Override
  @RequiredReadAction
  public @Nullable String getPresentableText(Object object) {
    if (!(object instanceof GraphQLElement)) return null;

    if (object instanceof GraphQLFile) {
      return ((GraphQLFile)object).getName();
    }

    if (object instanceof GraphQLSelectionSetOperationDefinition) {
      return "anonymous query"; // "{}" selection as root, which corresponds to anonymous query
    }

    if (object instanceof GraphQLInlineFragment) {
      String text = "... on";
      GraphQLTypeCondition typeCondition = ((GraphQLInlineFragment)object).getTypeCondition();
      if (typeCondition != null && typeCondition.getTypeName() != null) {
        text += " " + typeCondition.getTypeName().getName();
      }
      return text;
    }

    if (object instanceof GraphQLNamedElement) {
      String name = ((GraphQLNamedElement)object).getName();
      if (name == null && object instanceof GraphQLTypedOperationDefinition) {
        return "anonymous query"; // "query(args) {}"
      }
      return name;
    }

    if (object instanceof PsiNameIdentifierOwner) {
      final PsiElement nameIdentifier = ((PsiNameIdentifierOwner)object).getNameIdentifier();
      if (nameIdentifier != null) {
        return nameIdentifier.getText();
      }
    }

    if (object instanceof GraphQLObjectTypeDefinition) {
      GraphQLTypeNameDefinition definition = ((GraphQLObjectTypeDefinition)object).getTypeNameDefinition();
      return definition != null ? definition.getName() : ""; // type reference, e.g. "String", "[Int!]"
    }

    if (object instanceof GraphQLScalarTypeDefinition) {
      GraphQLTypeNameDefinition definition = ((GraphQLScalarTypeDefinition)object).getTypeNameDefinition();
      return definition != null ? definition.getName() : "";
    }

    return null;
  }

  @Override
  @RequiredReadAction
  public @Nullable PsiElement getLeafElement(DataContext dataContext) {
    PsiElement leafElement = super.getLeafElement(dataContext);
    if (leafElement instanceof GraphQLFieldsDefinition) {
      return leafElement.getParent();
    }
    if (leafElement instanceof GraphQLArgumentsDefinition) {
      return leafElement.getParent();
    }
    PsiElement element = leafElement;
    while (element instanceof GraphQLElement && !(element instanceof GraphQLFile) && getPresentableText(element) == null) {
      element = element.getParent();
    }
    if (element instanceof GraphQLFile) {
      return null;
    }
    if (element != leafElement && element instanceof PsiNameIdentifierOwner owner && owner.getNameIdentifier() != null) {
      return owner.getNameIdentifier();
    }
    return element;
  }
}
