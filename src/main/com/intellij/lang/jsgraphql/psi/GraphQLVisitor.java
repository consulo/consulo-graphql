package com.intellij.lang.jsgraphql.psi;

import consulo.language.psi.PsiElement;

public class GraphQLVisitor extends GraphQLVisitorBase {

  public void visitGraphQLFile(GraphQLFile file) {
    visitFile(file);
  }

  @Override
  public void visitElement(GraphQLElement o) {
    visitElement(((PsiElement)o));
  }
}
