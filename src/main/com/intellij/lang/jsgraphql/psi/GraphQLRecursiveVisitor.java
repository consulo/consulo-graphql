package com.intellij.lang.jsgraphql.psi;

import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiRecursiveVisitor;
import consulo.language.psi.PsiWalkingState;

public class GraphQLRecursiveVisitor extends GraphQLVisitor implements PsiRecursiveVisitor {
  private final PsiWalkingState myWalkingState = new PsiWalkingState(this) {
    @Override
    public void elementFinished(PsiElement element) {
      GraphQLRecursiveVisitor.this.elementFinished(element);
    }
  };

  protected void elementFinished(PsiElement element) {
  }

  @Override
  public void visitElement(PsiElement element) {
    super.visitElement(element);
    myWalkingState.elementStarted(element);
  }

  public void stopWalking() {
    myWalkingState.stopWalking();
  }
}
