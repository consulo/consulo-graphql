package com.intellij.lang.jsgraphql.ide.validation;

import com.intellij.lang.jsgraphql.ide.injection.GraphQLInjectionUtils;
import com.intellij.lang.jsgraphql.psi.GraphQLIdentifier;
import com.intellij.lang.jsgraphql.psi.GraphQLTypeSystemDefinition;
import com.intellij.lang.jsgraphql.schema.GraphQLKnownTypes;
import com.intellij.lang.jsgraphql.schema.library.GraphQLLibraryManager;
import com.intellij.lang.jsgraphql.types.GraphQLError;
import com.intellij.lang.jsgraphql.types.language.NamedNode;
import com.intellij.lang.jsgraphql.types.language.SourceLocation;
import com.intellij.lang.jsgraphql.types.schema.idl.errors.DirectiveIllegalArgumentTypeError;
import com.intellij.lang.jsgraphql.types.schema.idl.errors.IllegalNameError;
import com.intellij.lang.jsgraphql.types.schema.idl.errors.QueryOperationMissingError;
import com.intellij.lang.jsgraphql.types.schema.idl.errors.TypeExtensionMissingBaseTypeError;
import com.intellij.lang.jsgraphql.types.validation.ValidationError;
import com.intellij.lang.jsgraphql.types.validation.ValidationErrorType;
import consulo.annotation.component.ExtensionImpl;
import consulo.language.inject.InjectedLanguageManagerUtil;
import consulo.language.psi.PsiElement;
import consulo.language.psi.util.PsiTreeUtil;
import consulo.project.Project;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

import java.util.Set;
import java.util.stream.Collectors;

@ExtensionImpl
public final class GraphQLGeneralErrorFilter implements GraphQLErrorFilter {

  @Override
  public boolean isGraphQLErrorSuppressed(Project project,
                                          GraphQLError error,
                                          @Nullable PsiElement element) {
    if (error.getMessage().contains(GraphQLInjectionUtils.GRAPHQL_EXTERNAL_FRAGMENT)) {
      return true;
    }

    boolean isInInjectedLanguageBoundary = intersectsInjectedFragments(element);
    if (isInInjectedLanguageBoundary) {
      if ((error instanceof ValidationError validationError && validationError.getValidationErrorType() == ValidationErrorType.WrongType) ||
          error instanceof DirectiveIllegalArgumentTypeError) {
        return true;
      }
    }

    NamedNode<?> namedNode = error.getNode() instanceof NamedNode<?> node ? node : null;

    if (error instanceof QueryOperationMissingError) {
      return true;
    }

    if (isExpectedInLibraryDefinitions(error, namedNode)) {
      Set<String> roots = GraphQLLibraryManager.getInstance(project).getLibraryRoots().stream()
        .map(VirtualFile::getPath)
        .collect(Collectors.toSet());
      SourceLocation sourceLocation = namedNode != null ? namedNode.getSourceLocation() : null;
      String sourceName = sourceLocation != null ? sourceLocation.getSourceName() : null;
      return sourceName != null && roots.contains(sourceName);
    }

    if (error instanceof ValidationError validationError &&
        validationError.getValidationErrorType() == ValidationErrorType.MisplacedDirective) {
      // graphql-java KnownDirectives rule only recognizes executable directive locations, so ignore
      // the error if we're inside a type definition
      return PsiTreeUtil.getParentOfType(element, GraphQLTypeSystemDefinition.class) != null;
    }

    return false;
  }

  private static boolean isExpectedInLibraryDefinitions(GraphQLError error,
                                                        @Nullable NamedNode<?> namedNode) {
    String name = namedNode != null ? namedNode.getName() : null;
    return error instanceof TypeExtensionMissingBaseTypeError && GraphQLKnownTypes.QUERY_TYPE.equals(name) ||
           error instanceof IllegalNameError && name != null && name.startsWith("__");
  }

  private static boolean intersectsInjectedFragments(@Nullable PsiElement element) {
    PsiElement errorContext = element instanceof GraphQLIdentifier ? element.getParent() : element;
    return errorContext != null && InjectedLanguageManagerUtil.isInInjectedLanguagePrefixSuffix(errorContext);
  }
}
