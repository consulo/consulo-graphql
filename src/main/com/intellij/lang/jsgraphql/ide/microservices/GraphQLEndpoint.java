package com.intellij.lang.jsgraphql.ide.microservices;

import com.intellij.lang.jsgraphql.psi.GraphQLElement;
import com.intellij.lang.jsgraphql.psi.GraphQLFile;
import consulo.annotation.access.RequiredReadAction;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiNameIdentifierOwner;
import consulo.navigation.ItemPresentation;

public abstract class GraphQLEndpoint {
  private final GraphQLElement myItem;

  protected GraphQLEndpoint(GraphQLElement item) {
    myItem = item;
  }

  public GraphQLElement getItem() {
    return myItem;
  }

  @RequiredReadAction
  public abstract ItemPresentation getEndpointPresentation(GraphQLFile group);

  @RequiredReadAction
  public PsiElement getDocumentationElement() {
    if (myItem instanceof PsiNameIdentifierOwner owner) {
      PsiElement nameIdentifier = owner.getNameIdentifier();
      if (nameIdentifier != null) {
        return nameIdentifier;
      }
    }
    return myItem;
  }

  @RequiredReadAction
  public boolean isValidEndpoint() {
    return myItem.isValid();
  }
}
