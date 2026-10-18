package com.intellij.lang.jsgraphql.ide.validation.fixes;

import consulo.language.inject.InjectedLanguageManager;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import com.intellij.lang.jsgraphql.psi.GraphQLElementFactory;
import com.intellij.lang.jsgraphql.psi.GraphQLFile;
import com.intellij.lang.jsgraphql.psi.GraphQLPsiUtil;
import consulo.project.Project;
import consulo.language.psi.PsiComment;
import consulo.language.psi.PsiElement;
import consulo.language.util.IncorrectOperationException;
import org.jspecify.annotations.Nullable;
import java.util.Collections;
import java.util.List;

public class GraphQLSuppressForFileFix extends GraphQLSuppressByCommentFix {

  public GraphQLSuppressForFileFix(String toolId) {
    super(toolId, GraphQLFile.class, GraphQLLocalize.graphqlInspectionSuppressForFile());
  }

  @Override
  protected @Nullable List<? extends PsiElement> getCommentsFor(PsiElement container) {
    if (!(container instanceof GraphQLFile)) return Collections.emptyList();
    return GraphQLPsiUtil.getLeadingFileComments(((GraphQLFile)container));
  }

  @Override
  protected void createSuppression(Project project,
                                   PsiElement element,
                                   PsiElement container) throws IncorrectOperationException {
    if (!(container instanceof GraphQLFile)) return;

    boolean isInjected = InjectedLanguageManager.getInstance(project).isInjectedFragment(((GraphQLFile)container));

    PsiComment comment = createComment(project, element);
    PsiElement firstChild = container.getFirstChild();
    if (firstChild != null) {
      PsiElement added = container.addBefore(comment, firstChild);
      container.addAfter(GraphQLElementFactory.createNewLine(project), added);
      if (isInjected) {
        container.addBefore(GraphQLElementFactory.createNewLine(project), added);
      }
    }
    else {
      container.add(comment);
    }
  }
}
