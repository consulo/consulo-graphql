package com.intellij.lang.jsgraphql.ide.validation;

import consulo.annotation.component.ExtensionImpl;
import consulo.application.Application;
import consulo.language.Language;
import consulo.language.editor.inspection.InspectionSuppressor;
import consulo.language.editor.inspection.SuppressQuickFix;
import consulo.language.editor.inspection.SuppressionUtil;
import com.intellij.lang.jsgraphql.GraphQLLanguage;
import com.intellij.lang.jsgraphql.ide.validation.fixes.GraphQLSuppressByCommentFix;
import com.intellij.lang.jsgraphql.ide.validation.fixes.GraphQLSuppressForFileFix;
import com.intellij.lang.jsgraphql.psi.GraphQLDefinition;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import com.intellij.lang.jsgraphql.psi.GraphQLPsiUtil;
import consulo.language.psi.PsiComment;
import consulo.language.psi.PsiElement;
import consulo.util.collection.ContainerUtil;
import org.jspecify.annotations.Nullable;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@ExtensionImpl
public final class GraphQLInspectionSuppressor implements InspectionSuppressor {
  public static final Pattern SUPPRESS_IN_LINE_COMMENT_PATTERN = Pattern.compile("#" + SuppressionUtil.COMMON_SUPPRESS_REGEXP);

  @Override
  public boolean isSuppressedFor(PsiElement element, String toolId) {
    if (SuppressionUtil.getStatementToolSuppressedIn(element, toolId, GraphQLDefinition.class, SUPPRESS_IN_LINE_COMMENT_PATTERN) != null) {
      return true;
    }

    List<PsiComment> fileComments = GraphQLPsiUtil.getLeadingFileComments(element.getContainingFile());
    if (ContainerUtil.exists(fileComments, comment -> isSuppressedInComment(comment, toolId))) {
      return true;
    }

    return Application.get().getExtensionPoint(GraphQLErrorFilter.class).anyMatchSafe(
      filter -> filter.isInspectionSuppressed(element.getProject(), toolId, element)
    );
  }

  @Override
  public SuppressQuickFix[] getSuppressActions(@Nullable PsiElement element,
                                               String toolId) {
    if (element == null) return SuppressQuickFix.EMPTY_ARRAY;

    return new SuppressQuickFix[]{
      new GraphQLSuppressForFileFix(toolId),
      new GraphQLSuppressByCommentFix(
        toolId, GraphQLDefinition.class, GraphQLLocalize.graphqlInspectionSuppressForDefinition()),
    };
  }

  @Override
  public Language getLanguage() {
    return GraphQLLanguage.INSTANCE;
  }

  private static boolean isSuppressedInComment(PsiComment comment, String toolId) {
    String text = comment.getText();
    Matcher matcher = SUPPRESS_IN_LINE_COMMENT_PATTERN.matcher(text);
    return matcher.matches() && SuppressionUtil.isInspectionToolIdMentioned(matcher.group(1), toolId);
  }
}
