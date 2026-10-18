/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.validation;

import consulo.language.editor.inspection.scheme.InspectionManager;
import consulo.language.editor.inspection.LocalQuickFix;
import consulo.language.editor.inspection.ProblemDescriptor;
import consulo.language.editor.inspection.ProblemHighlightType;
import consulo.language.editor.annotation.AnnotationHolder;
import consulo.language.editor.annotation.Annotator;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigProvider;
import com.intellij.lang.jsgraphql.ide.resolve.GraphQLResolveUtil;
import com.intellij.lang.jsgraphql.ide.validation.fixes.GraphQLMissingTypeFix;
import com.intellij.lang.jsgraphql.ide.validation.fixes.GraphQLRenameElementFix;
import com.intellij.lang.jsgraphql.ide.validation.inspections.GraphQLInspection;
import com.intellij.lang.jsgraphql.ide.validation.inspections.GraphQLUnresolvedReferenceInspection;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import com.intellij.lang.jsgraphql.psi.GraphQLArgument;
import com.intellij.lang.jsgraphql.psi.GraphQLArgumentsDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLDirective;
import com.intellij.lang.jsgraphql.psi.GraphQLDirectiveLocation;
import com.intellij.lang.jsgraphql.psi.GraphQLEnumValue;
import com.intellij.lang.jsgraphql.psi.GraphQLField;
import com.intellij.lang.jsgraphql.psi.GraphQLFieldDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLFragmentSpread;
import com.intellij.lang.jsgraphql.psi.GraphQLIdentifier;
import com.intellij.lang.jsgraphql.psi.GraphQLObjectField;
import com.intellij.lang.jsgraphql.psi.GraphQLTypeName;
import com.intellij.lang.jsgraphql.psi.GraphQLTypeScopeProvider;
import com.intellij.lang.jsgraphql.schema.GraphQLSchemaInfo;
import com.intellij.lang.jsgraphql.schema.GraphQLSchemaProvider;
import com.intellij.lang.jsgraphql.schema.GraphQLSchemaUtil;
import com.intellij.lang.jsgraphql.types.schema.GraphQLFieldsContainer;
import com.intellij.lang.jsgraphql.types.schema.GraphQLInputFieldsContainer;
import com.intellij.lang.jsgraphql.types.schema.GraphQLInputObjectField;
import com.intellij.lang.jsgraphql.types.schema.GraphQLInterfaceType;
import com.intellij.lang.jsgraphql.types.schema.GraphQLObjectType;
import com.intellij.lang.jsgraphql.types.schema.GraphQLType;
import consulo.localize.LocalizeValue;
import consulo.project.Project;
import consulo.util.lang.Pair;
import consulo.application.util.registry.Registry;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFile;
import consulo.language.psi.PsiNamedElement;
import consulo.language.psi.PsiReference;
import consulo.language.psi.util.PsiTreeUtil;
import consulo.util.collection.ContainerUtil;
import consulo.util.lang.ObjectUtil;
import org.jspecify.annotations.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static com.intellij.lang.jsgraphql.ide.validation.inspections.GraphQLInspection.createAnnotation;

public final class GraphQLValidationAnnotator implements Annotator {

  @Override
  public void annotate(PsiElement psiElement, AnnotationHolder annotationHolder) {
    Project project = psiElement.getProject();
    PsiFile file = annotationHolder.getCurrentAnnotationSession().getFile();
    if (GraphQLInspection.isEditorInspectionHighlightingDisabled(project, file) ||
        !GraphQLConfigProvider.getInstance(project).isInitialized()) {
      return;
    }

    GraphQLSchemaInfo schemaInfo = GraphQLSchemaProvider.getInstance(project).getSchemaInfo(psiElement);
    if (schemaInfo.isTooComplex() && !Registry.is("graphql.error.validation.for.complex.schemas", true)) {
      return;
    }

    // identifiers - fields, fragment spreads, field arguments, directives, type names, input object fields
    if (psiElement instanceof GraphQLIdentifier) {
      checkIdentifierReferences(psiElement, annotationHolder);
    }

    // valid directive location names
    if (psiElement instanceof GraphQLDirectiveLocation) {
      checkDirectiveLocation(psiElement, annotationHolder);
    }

    // valid enum value names according to spec
    if (psiElement instanceof GraphQLEnumValue) {
      checkEnumValues((GraphQLEnumValue)psiElement, annotationHolder);
    }
  }

  private static void checkEnumValues(GraphQLEnumValue psiElement, AnnotationHolder annotationHolder) {
    final GraphQLIdentifier nameIdentifier = psiElement.getNameIdentifier();
    final String enumValueName = nameIdentifier.getText();
    if ("true".equals(enumValueName) || "false".equals(enumValueName) || "null".equals(enumValueName)) {
      createAnnotation(
        annotationHolder,
        nameIdentifier,
        GraphQLLocalize.graphqlValidationEnumValuesCanNotBeNamed0(enumValueName).get()
      );
    }
  }

  private static void checkDirectiveLocation(PsiElement psiElement, AnnotationHolder annotationHolder) {
    final PsiReference reference = psiElement.getReference();
    if (reference != null && reference.resolve() != null) {
      return;
    }

    createAnnotation(
      annotationHolder, psiElement, GraphQLLocalize.graphqlValidationUnknownDirectiveLocation0(psiElement.getText()).get(),
      GraphQLUnresolvedReferenceInspection.class, builder -> builder.highlightType(ProblemHighlightType.LIKE_UNKNOWN_SYMBOL)
    );
  }

  private static void checkIdentifierReferences(PsiElement element, AnnotationHolder annotationHolder) {
    Project project = element.getProject();

    final PsiReference reference = element.getReference();
    if (reference != null && reference.resolve() != null) {
      return;
    }

    final PsiElement parent = element.getParent();
    final GraphQLTypeScopeProvider typeScopeProvider = PsiTreeUtil.getParentOfType(parent, GraphQLTypeScopeProvider.class);
    GraphQLType typeScope = null;
    if (typeScopeProvider != null) {
      typeScope = typeScopeProvider.getTypeScope();
      if (typeScope != null) {
        // unwrap non-nulls and lists for type and field hints
        typeScope = GraphQLSchemaUtil.getUnmodified(typeScope);
      }
    }

    String message = null;

    // fixes to automatically rename misspelled identifiers
    final List<LocalQuickFix> fixes = new ArrayList<>();
    Consumer<List<String>> createFixes = (List<String> suggestions) ->
      suggestions.forEach(suggestion -> fixes.add(new GraphQLRenameElementFix((PsiNamedElement)element, suggestion)));

    if (parent instanceof GraphQLField) {
      message = GraphQLLocalize.graphqlValidationUnknownField0(element.getText()).get();
      if (typeScope != null) {
        String definitionType = "";
        if (typeScope instanceof GraphQLObjectType) {
          definitionType = GraphQLLocalize.graphqlValidationObjectType().get();
        }
        else if (typeScope instanceof GraphQLInterfaceType) {
          definitionType = GraphQLLocalize.graphqlValidationInterfaceType().get();
        }
        if (!definitionType.isEmpty()) {
          definitionType += " ";
        }
        message += " " + GraphQLLocalize.graphqlValidationOn0Type1(definitionType, GraphQLSchemaUtil.getTypeName(typeScope)).get();
        final List<String> suggestions = getFieldNameSuggestions(element.getText(), typeScope);
        if (suggestions != null && !suggestions.isEmpty()) {
          message += GraphQLLocalize.graphqlValidationDidYouMean0(formatSuggestions(suggestions)).get();
          createFixes.accept(suggestions);
        }
      }
      else {
        // no type info available from the parent
        message += GraphQLLocalize.graphqlValidationParentSelectionOrOperationDoesNotResolveToAValidSchemaType().get();
      }
    }
    else if (parent instanceof GraphQLFragmentSpread) {
      message = GraphQLLocalize.graphqlValidationUnknownFragmentSpread0(element.getText()).get();
    }
    else if (parent instanceof GraphQLArgument) {
      message = GraphQLLocalize.graphqlValidationUnknownArgument0(element.getText()).get();
      if (typeScope != null) {
        final List<String> suggestions = getArgumentNameSuggestions(element);
        if (!suggestions.isEmpty()) {
          message += GraphQLLocalize.graphqlValidationDidYouMean0(formatSuggestions(suggestions)).get();
          createFixes.accept(suggestions);
        }
      }
    }
    else if (parent instanceof GraphQLDirective) {
      message = GraphQLLocalize.graphqlValidationUnknownDirective0(element.getText()).get();
    }
    else if (parent instanceof GraphQLObjectField) {
      message = GraphQLLocalize.graphqlValidationUnknownField0(element.getText()).get();
      if (typeScope != null) {
        message += " " + GraphQLLocalize.graphqlValidationOnInputType0(GraphQLSchemaUtil.getTypeName(typeScope)).get();
        final List<String> suggestions = getFieldNameSuggestions(element.getText(), typeScope);
        if (suggestions != null && !suggestions.isEmpty()) {
          message += GraphQLLocalize.graphqlValidationDidYouMean0(formatSuggestions(suggestions)).get();
          createFixes.accept(suggestions);
        }
      }
    }
    else if (parent instanceof GraphQLTypeName) {
      message = GraphQLLocalize.graphqlValidationUnknownType0(element.getText()).get();
      fixes.addAll(GraphQLMissingTypeFix.getApplicableFixes((GraphQLIdentifier)element));
    }

    if (message == null) {
      return;
    }

    String finalMessage = message;
    createAnnotation(annotationHolder, element, message, GraphQLUnresolvedReferenceInspection.class, builder -> {
      builder = builder.highlightType(ProblemHighlightType.LIKE_UNKNOWN_SYMBOL);

      if (!fixes.isEmpty()) {
        final InspectionManager inspectionManager = InspectionManager.getInstance(project);
        final ProblemDescriptor problemDescriptor = inspectionManager.newProblemDescriptor(LocalizeValue.of(finalMessage))
          .range(element, element)
          .highlightType(ProblemHighlightType.LIKE_UNKNOWN_SYMBOL)
          .onTheFly(true)
          .create();
        for (LocalQuickFix fix : fixes) {
          builder = builder.newLocalQuickFix(fix, problemDescriptor).registerFix();
        }
      }

      return builder;
    });
  }

  private static List<String> getArgumentNameSuggestions(PsiElement argument) {
    final GraphQLField field = PsiTreeUtil.getParentOfType(argument, GraphQLField.class);
    final GraphQLFieldDefinition fieldDefinition = ObjectUtil.tryCast(GraphQLResolveUtil.resolve(field), GraphQLFieldDefinition.class);
    if (fieldDefinition != null) {
      final GraphQLArgumentsDefinition argumentsDefinition = fieldDefinition.getArgumentsDefinition();
      if (argumentsDefinition != null) {
        final List<String> argumentNames = new ArrayList<>();
        argumentsDefinition.getInputValueDefinitionList().forEach(arg -> {
          if (arg.getName() != null) {
            argumentNames.add(arg.getName());
          }
        });
        return getSuggestions(argument.getText(), argumentNames);
      }
    }
    return Collections.emptyList();
  }

  private static List<String> getFieldNameSuggestions(String fieldName, GraphQLType typeScope) {
    List<String> fieldNames = null;
    if (typeScope instanceof GraphQLFieldsContainer) {
      fieldNames = ContainerUtil.map(((GraphQLFieldsContainer)typeScope).getFieldDefinitions(),
                                     com.intellij.lang.jsgraphql.types.schema.GraphQLFieldDefinition::getName);
    }
    else if (typeScope instanceof GraphQLInputFieldsContainer) {
      fieldNames = ContainerUtil.map(((GraphQLInputFieldsContainer)typeScope).getFieldDefinitions(), GraphQLInputObjectField::getName);
    }
    if (fieldNames != null) {
      return getSuggestions(fieldName, fieldNames);
    }
    return Collections.emptyList();
  }

  private static List<String> getSuggestions(@Nullable String text, List<String> candidates) {
    if (text == null) return Collections.emptyList();

    return candidates.stream()
      .filter(s -> !text.equals(s))
      .map(suggestion -> new Pair<>(suggestion, optimalAlignment(text, suggestion, false)))
      .filter(p -> p.second <= 2)
      .sorted(Comparator.comparingInt(p -> p.second))
      .map(p -> p.first).collect(Collectors.toList());
  }

  private static @Nullable String formatSuggestions(@Nullable List<String> suggestions) {
    if (suggestions != null && !suggestions.isEmpty()) {
      String suggestionDelimiter = GraphQLLocalize.graphqlValidationFieldNameSuggestionDelimiter().get();
      return "\"" + String.join("\"" + suggestionDelimiter + " \"", suggestions) + "\"";
    }
    return null;
  }

  private static int optimalAlignment(CharSequence str1, CharSequence str2, boolean caseSensitive) {
    if (str1.length() > str2.length()) {
      CharSequence tmp = str1;
      str1 = str2;
      str2 = tmp;
    }
    final int length1 = str1.length();
    final int length2 = str2.length();
    if (length1 == 0) {
      return length2;
    }
    int[] v0 = new int[length1 + 1];
    int[] v1 = new int[length1 + 1];
    int[] v2 = new int[length1 + 1];
    for (int i = 1; i <= length1; i++) v1[i] = i;
    for (int j = 0; j < length2; j++) {
      v2[0] = j + 1;

      for (int i = 0; i < length1; i++) {
        final int cost = equalChars(str1.charAt(i), str2.charAt(j), caseSensitive) ? 0 : 1;
        v2[i + 1] = Math.min(Math.min(v2[i] + 1, v1[i + 1] + 1), v1[i] + cost);

        if (i > 0 && j > 0 &&
            equalChars(str2.charAt(j), str1.charAt(i - 1), caseSensitive) && equalChars(str1.charAt(i), str2.charAt(j - 1), caseSensitive)) {
          v2[i + 1] = Math.min(v2[i + 1], v0[i - 1] + cost);
        }
      }
      int[] temp = v0;
      v0 = v1;
      v1 = v2;
      v2 = temp;
    }

    return v1[length1];
  }

  private static boolean equalChars(char c1, char c2, boolean caseSensitive) {
    return caseSensitive ? c1 == c2 : Character.toLowerCase(c1) == Character.toLowerCase(c2);
  }
}
