package com.intellij.lang.jsgraphql.ide.validation;

import com.intellij.lang.jsgraphql.types.GraphQLError;
import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ExtensionAPI;
import consulo.project.Project;
import consulo.language.psi.PsiElement;
import org.jspecify.annotations.Nullable;

@ExtensionAPI(ComponentScope.APPLICATION)
public interface GraphQLErrorFilter {
  default boolean isGraphQLErrorSuppressed(Project project, GraphQLError error, @Nullable PsiElement element) {
    return false;
  }

  default boolean isInspectionSuppressed(Project project,
                                         String toolId,
                                         PsiElement element) {
    return false;
  }
}
