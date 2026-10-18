package com.intellij.lang.jsgraphql.ide.validation.fixes;

import consulo.language.editor.inspection.SuppressByCommentFix;
import consulo.language.editor.inspection.SuppressionUtil;
import consulo.language.editor.rawHighlight.HighlightDisplayKey;
import consulo.localize.LocalizeValue;
import consulo.project.Project;
import consulo.language.psi.PsiComment;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiParserFacade;
import consulo.language.util.IncorrectOperationException;

import static consulo.language.editor.inspection.SuppressionUtil.SUPPRESS_INSPECTIONS_TAG_NAME;

public class GraphQLSuppressByCommentFix extends SuppressByCommentFix {

  private final LocalizeValue myText;

  public GraphQLSuppressByCommentFix(String toolId,
                                     Class<? extends PsiElement> suppressionHolderClass,
                                     LocalizeValue text) {
    super(new HighlightDisplayKey(toolId, toolId), suppressionHolderClass);
    myText = text;
  }

  @Override
  public LocalizeValue getText() {
    return myText;
  }

  @Override
  protected void createSuppression(Project project,
                                   PsiElement element,
                                   PsiElement container) throws IncorrectOperationException {
    PsiComment comment = createComment(project, element);
    PsiElement parent = container.getParent();
    PsiElement added = parent.addBefore(comment, container);
    parent.addAfter(PsiParserFacade.getInstance(project).createWhiteSpaceFromText("\n"), added);
  }

  protected PsiComment createComment(Project project, PsiElement element) {
    final String text = String.format(" %s %s", SUPPRESS_INSPECTIONS_TAG_NAME, myID);
    return SuppressionUtil.createComment(project, text, getCommentLanguage(element));
  }
}
