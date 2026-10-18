package com.intellij.lang.jsgraphql.frameworks.federation;

import com.intellij.lang.jsgraphql.ide.validation.GraphQLErrorFilter;
import com.intellij.lang.jsgraphql.schema.library.GraphQLBundledLibraryTypes;
import com.intellij.lang.jsgraphql.types.GraphQLError;
import com.intellij.lang.jsgraphql.types.language.NamedNode;
import com.intellij.lang.jsgraphql.types.schema.idl.errors.EmptyUnionTypeError;
import consulo.annotation.component.ExtensionImpl;
import consulo.project.Project;
import consulo.language.psi.PsiElement;
import org.jspecify.annotations.Nullable;
import java.util.Objects;

@ExtensionImpl
public final class GraphQLFederationErrorFilter implements GraphQLErrorFilter {

  @Override
  public boolean isGraphQLErrorSuppressed(Project project,
                                          GraphQLError error,
                                          @Nullable PsiElement element) {
    if (!GraphQLBundledLibraryTypes.FEDERATION.isEnabled(project)) {
      return false;
    }

    if (error instanceof EmptyUnionTypeError && error.getNode() instanceof NamedNode) {
      return Objects.equals(((NamedNode<?>)error.getNode()).getName(), GraphQLFederationKnownTypes.ENTITY);
    }

    return false;
  }
}
