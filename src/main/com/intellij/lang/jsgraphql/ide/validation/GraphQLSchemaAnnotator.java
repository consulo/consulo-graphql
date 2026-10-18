/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.validation;

import consulo.language.editor.annotation.AnnotationHolder;
import consulo.language.editor.annotation.Annotator;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigProvider;
import com.intellij.lang.jsgraphql.ide.validation.inspections.GraphQLInspection;
import com.intellij.lang.jsgraphql.psi.GraphQLDirective;
import com.intellij.lang.jsgraphql.psi.GraphQLFile;
import com.intellij.lang.jsgraphql.psi.GraphQLInlineFragment;
import com.intellij.lang.jsgraphql.psi.GraphQLNamedTypeDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLNamedTypeExtension;
import com.intellij.lang.jsgraphql.psi.GraphQLPsiUtil;
import com.intellij.lang.jsgraphql.psi.GraphQLTypeCondition;
import com.intellij.lang.jsgraphql.psi.GraphQLTypeName;
import com.intellij.lang.jsgraphql.psi.GraphQLTypeNameDefinition;
import com.intellij.lang.jsgraphql.schema.GraphQLSchemaInfo;
import com.intellij.lang.jsgraphql.schema.GraphQLSchemaProvider;
import com.intellij.lang.jsgraphql.schema.GraphQLTypeDefinitionUtil;
import com.intellij.lang.jsgraphql.types.GraphQLError;
import com.intellij.lang.jsgraphql.types.language.Node;
import com.intellij.lang.jsgraphql.types.language.SourceLocation;
import com.intellij.lang.jsgraphql.types.validation.ValidationError;
import com.intellij.lang.jsgraphql.types.validation.ValidationErrorType;
import com.intellij.lang.jsgraphql.types.validation.Validator;
import consulo.application.Application;
import consulo.logging.Logger;
import consulo.component.ProcessCanceledException;
import consulo.project.Project;
import consulo.application.util.registry.Registry;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFile;
import consulo.language.psi.PsiWhiteSpace;
import consulo.language.impl.ast.LeafElement;
import consulo.language.impl.ast.TreeUtil;
import consulo.language.psi.util.PsiTreeUtil;
import consulo.util.collection.ContainerUtil;
import org.jspecify.annotations.Nullable;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CancellationException;

public final class GraphQLSchemaAnnotator implements Annotator {
  private static final Logger LOG = Logger.getInstance(GraphQLSchemaAnnotator.class);

  @Override
  public void annotate(PsiElement psiElement, AnnotationHolder annotationHolder) {
    if (!(psiElement instanceof GraphQLFile file)) return;

    Project project = psiElement.getProject();

    if (GraphQLInspection.isEditorInspectionHighlightingDisabled(project, file) ||
        !GraphQLConfigProvider.getInstance(project).isInitialized()) {
      return;
    }

    try {
      GraphQLSchemaInfo schemaInfo = GraphQLSchemaProvider.getInstance(project).getSchemaInfo(psiElement);
      if (schemaInfo.isTooComplex() && !Registry.is("graphql.error.validation.for.complex.schemas", true)) {
        return;
      }

      List<GraphQLError> schemaErrors = schemaInfo.getErrors(project);
      if (!schemaErrors.isEmpty()) {
        showSchemaErrors(annotationHolder, schemaErrors, file);
      }
      else {
        showDocumentErrors(annotationHolder, schemaInfo, file);
      }
    }
    catch (ProcessCanceledException e) {
      throw e;
    }
    catch (CancellationException e) {
      // ignore
    }
    catch (Exception e) {
      LOG.info(e);
    }
  }

  private static void showDocumentErrors(AnnotationHolder annotationHolder,
                                         GraphQLSchemaInfo schemaInfo,
                                         GraphQLFile file) {
    List<? extends GraphQLError> errors = validateQueryDocument(schemaInfo, file);

    for (GraphQLError error : errors) {
      if (!(error instanceof ValidationError validationError)) {
        if (LOG.isDebugEnabled()) {
          LOG.debug(String.format("Ignored validation error: type=%s, message=%s", error.getClass().getName(), error.getMessage()));
        }
        continue;
      }

      final ValidationErrorType validationErrorType = validationError.getValidationErrorType();
      if (validationErrorType == null) {
        continue;
      }

      switch (validationErrorType) {
        case DefaultForNonNullArgument,
             WrongType,
             SubSelectionRequired,
             SubSelectionNotAllowed,
             BadValueForDefaultArg,
             InlineFragmentTypeConditionInvalid,
             FragmentTypeConditionInvalid,
             UnknownArgument,
             NonInputTypeOnVariable,
             MissingFieldArgument,
             MissingDirectiveArgument,
             VariableTypeMismatch,
             MisplacedDirective,
             UndefinedVariable,
             UnusedVariable,
             FragmentCycle,
             FieldsConflict,
             InvalidFragmentType,
             LoneAnonymousOperationViolation,
             DuplicateFragmentName,
             DuplicateDirectiveName,
             DuplicateArgumentNames,
             DuplicateVariableName -> processValidationError(annotationHolder, file, validationError);

        case NonExecutableDefinition,
             UnknownType,
             UnusedFragment,
             DuplicateOperationName,
             NullValueForNonNullArgument,
             InvalidSyntax,
             FieldUndefined,
             UndefinedFragment,
             UnknownDirective -> {
        }
      }
    }
  }

  private static List<? extends GraphQLError> validateQueryDocument(GraphQLSchemaInfo schemaInfo,
                                                                             GraphQLFile file) {
    return new Validator().validateDocument(schemaInfo.getSchema(), file.getDocument());
  }

  private static void showSchemaErrors(AnnotationHolder annotationHolder,
                                       List<GraphQLError> schemaErrors,
                                       GraphQLFile file) {
    for (GraphQLError error : schemaErrors) {
      Collection<? extends PsiElement> elements = getElementsToAnnotate(file, error);
      for (PsiElement element : elements) {
        String errorMessage = error.getMessage();
        createErrorAnnotation(annotationHolder, error, element, errorMessage);
      }
    }
  }

  private static Collection<PsiElement> getElementsToAnnotate(PsiFile containingFile, GraphQLError error) {
    Node<?> node = error.getNode();
    if (node != null) {
      PsiElement element = GraphQLTypeDefinitionUtil.findElement(node, containingFile.getProject());
      if (element != null) {
        return element.isValid() && element.getContainingFile() == containingFile
               ? Collections.singletonList(element)
               : Collections.emptyList();
      }
    }

    List<SourceLocation> locations = error.getLocations();
    if (locations == null) {
      return Collections.emptyList();
    }

    String currentFileName = GraphQLPsiUtil.getPhysicalFileName(containingFile);
    return ContainerUtil.mapNotNull(locations, location -> {
      if (!currentFileName.equals(location.getSourceName())) {
        return null;
      }

      PsiElement element = GraphQLTypeDefinitionUtil.findElement(location, containingFile.getProject());
      if (element != null) {
        return element.isValid() && element.getContainingFile() == containingFile ? element : null;
      }

      return null;
    });
  }

  private static void processValidationError(AnnotationHolder annotationHolder,
                                             PsiFile containingFile,
                                             ValidationError validationError) {
    for (PsiElement element : getElementsToAnnotate(containingFile, validationError)) {
      String errorMessage = validationError.getMessage();
      final String message = Optional.ofNullable(validationError.getDescription()).orElse(errorMessage);
      createErrorAnnotation(annotationHolder, validationError, element, message);
    }
  }

  @SuppressWarnings("rawtypes")
  private static void createErrorAnnotation(AnnotationHolder annotationHolder,
                                            GraphQLError error,
                                            PsiElement element,
                                            @Nullable String message) {
    if (message == null) return;
    if (Application.get().getExtensionPoint(GraphQLErrorFilter.class).anyMatchSafe(
      filter -> filter.isGraphQLErrorSuppressed(element.getProject(), error, element))
    ) {
      return;
    }

    GraphQLInspection.createAnnotation(annotationHolder, element, message, error.getInspectionClass(), builder -> {
      return builder.range(getAnnotationAnchor(element));
    });
  }

  private static PsiElement getAnnotationAnchor(PsiElement element) {
    if (element instanceof PsiWhiteSpace) {
      PsiElement next = PsiTreeUtil.skipWhitespacesForward(element);
      if (next != null) {
        element = next;
      }
    }
    if (element instanceof GraphQLNamedTypeDefinition) {
      GraphQLTypeNameDefinition typeName = ((GraphQLNamedTypeDefinition)element).getTypeNameDefinition();
      if (typeName != null) {
        return typeName.getNameIdentifier();
      }
    }
    if (element instanceof GraphQLNamedTypeExtension) {
      GraphQLTypeName typeName = ((GraphQLNamedTypeExtension)element).getTypeName();
      if (typeName != null) {
        return typeName.getNameIdentifier();
      }
    }
    if (element instanceof GraphQLInlineFragment) {
      GraphQLTypeCondition typeCondition = ((GraphQLInlineFragment)element).getTypeCondition();
      if (typeCondition != null) {
        element = typeCondition;
      }
    }
    if (element instanceof GraphQLTypeCondition) {
      GraphQLTypeName typeName = ((GraphQLTypeCondition)element).getTypeName();
      if (typeName != null) {
        return typeName;
      }
    }
    if (element instanceof GraphQLDirective) {
      return element;
    }

    element = GraphQLPsiUtil.skipDeclarationDescription(element);
    LeafElement leaf = TreeUtil.findFirstLeaf(element.getNode());
    if (leaf != null) {
      element = leaf.getPsi();
    }

    return element;
  }
}
