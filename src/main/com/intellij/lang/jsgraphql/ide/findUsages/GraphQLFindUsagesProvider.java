/*
 *  Copyright (c) 2015-present, Jim Kynde Meyer
 *  All rights reserved.
 *
 *  This source code is licensed under the MIT license found in the
 *  LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.findUsages;

import com.intellij.lang.jsgraphql.GraphQLLanguage;
import com.intellij.lang.jsgraphql.GraphQLUtil;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import com.intellij.lang.jsgraphql.psi.GraphQLDirectiveDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLElement;
import com.intellij.lang.jsgraphql.psi.GraphQLEnumValue;
import com.intellij.lang.jsgraphql.psi.GraphQLFieldDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLFragmentDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLIdentifier;
import com.intellij.lang.jsgraphql.psi.GraphQLInputValueDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLNamedElement;
import com.intellij.lang.jsgraphql.psi.GraphQLTypeNameDefinition;
import consulo.annotation.component.ExtensionImpl;
import consulo.language.Language;
import consulo.language.cacheBuilder.WordsScanner;
import consulo.language.findUsage.FindUsagesProvider;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiNamedElement;
import org.jspecify.annotations.Nullable;

/**
 * Find usages for named GraphQL PSI elements
 * @see GraphQLNamedElement
 */
@ExtensionImpl
public final class GraphQLFindUsagesProvider implements FindUsagesProvider {
  @Override
  public @Nullable WordsScanner getWordsScanner() {
    return null;
  }

  @Override
  public boolean canFindUsagesFor(PsiElement psiElement) {
    return psiElement.isValid() && psiElement instanceof GraphQLElement && psiElement instanceof PsiNamedElement;
  }

  @Override
  public String getHelpId(PsiElement psiElement) {
    return "reference.dialogs.findUsages.other";
  }

  @Override
  public String getType(PsiElement element) {
    if (element instanceof GraphQLIdentifier) {
      PsiElement parent = element.getParent();
      if (parent instanceof GraphQLTypeNameDefinition) {
        return GraphQLLocalize.graphqlFindUsageType().get();
      }
      else if (parent instanceof GraphQLFieldDefinition) {
        return GraphQLLocalize.graphqlFindUsageField().get();
      }
      else if (parent instanceof GraphQLInputValueDefinition) {
        return GraphQLLocalize.graphqlFindUsageArgument().get();
      }
      else if (parent instanceof GraphQLFragmentDefinition) {
        return GraphQLLocalize.graphqlFindUsageFragment().get();
      }
      else if (parent instanceof GraphQLEnumValue) {
        return GraphQLLocalize.graphqlFindUsageEnumValue().get();
      }
      else if (parent instanceof GraphQLDirectiveDefinition) {
        return GraphQLLocalize.graphqlFindUsageDirective().get();
      }
    }

    return GraphQLLocalize.graphqlFindUsageUnknown().get();
  }

  @Override
  public String getDescriptiveName(PsiElement element) {
    PsiNamedElement namedElement = GraphQLUtil.asSafely(element.getParent(), PsiNamedElement.class);
    String name = namedElement != null ? namedElement.getName() : null;
    return name != null ? name : "";
  }

  @Override
  public String getNodeText(PsiElement element, boolean useFullName) {
    PsiNamedElement namedElement = GraphQLUtil.asSafely(element.getParent(), PsiNamedElement.class);
    String name = namedElement != null ? namedElement.getName() : null;
    return name != null ? name : element.getText();
  }

  @Override
  public Language getLanguage() {
    return GraphQLLanguage.INSTANCE;
  }
}
