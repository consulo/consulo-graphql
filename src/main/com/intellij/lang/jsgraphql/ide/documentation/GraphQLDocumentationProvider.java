/*
 *  Copyright (c) 2015-present, Jim Kynde Meyer
 *  All rights reserved.
 *
 *  This source code is licensed under the MIT license found in the
 *  LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.documentation;

import com.intellij.lang.jsgraphql.GraphQLConstants;
import com.intellij.lang.jsgraphql.GraphQLLanguage;
import com.intellij.lang.jsgraphql.psi.GraphQLDescription;
import com.intellij.lang.jsgraphql.psi.GraphQLDescriptionAware;
import com.intellij.lang.jsgraphql.psi.GraphQLDirectiveDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLElement;
import com.intellij.lang.jsgraphql.psi.GraphQLEnumValue;
import com.intellij.lang.jsgraphql.psi.GraphQLFieldDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLFragmentDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLIdentifier;
import com.intellij.lang.jsgraphql.psi.GraphQLInputObjectTypeDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLInputObjectTypeExtensionDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLInputValueDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLNamedElement;
import com.intellij.lang.jsgraphql.psi.GraphQLPsiUtil;
import com.intellij.lang.jsgraphql.psi.GraphQLType;
import com.intellij.lang.jsgraphql.psi.GraphQLTypeCondition;
import com.intellij.lang.jsgraphql.psi.GraphQLTypeName;
import com.intellij.lang.jsgraphql.psi.GraphQLTypeNameDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLTypeSystemDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLTypedOperationDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLVariable;
import com.intellij.lang.jsgraphql.psi.GraphQLVariableDefinition;
import com.intellij.lang.jsgraphql.schema.GraphQLSchemaProvider;
import com.intellij.lang.jsgraphql.schema.GraphQLSchemaUtil;
import com.intellij.lang.jsgraphql.types.schema.GraphQLArgument;
import com.intellij.lang.jsgraphql.types.schema.GraphQLDirective;
import com.intellij.lang.jsgraphql.types.schema.GraphQLEnumType;
import com.intellij.lang.jsgraphql.types.schema.GraphQLEnumValueDefinition;
import com.intellij.lang.jsgraphql.types.schema.GraphQLFieldsContainer;
import com.intellij.lang.jsgraphql.types.schema.GraphQLInputObjectField;
import com.intellij.lang.jsgraphql.types.schema.GraphQLInputObjectType;
import com.intellij.lang.jsgraphql.types.schema.GraphQLInputType;
import com.intellij.lang.jsgraphql.types.schema.GraphQLOutputType;
import com.intellij.lang.jsgraphql.types.schema.GraphQLSchema;
import consulo.annotation.component.ExtensionImpl;
import consulo.language.Language;
import consulo.language.editor.documentation.DocumentationMarkup;
import consulo.language.editor.documentation.DocumentationProviderEx;
import consulo.language.editor.documentation.LanguageDocumentationProvider;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiManager;
import consulo.language.psi.util.PsiTreeUtil;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;

@ExtensionImpl
public class GraphQLDocumentationProvider extends DocumentationProviderEx implements LanguageDocumentationProvider {
  @Override
  public @Nullable String getQuickNavigateInfo(@Nullable PsiElement element, @Nullable PsiElement originalElement) {
    if (isDocumentationSupported(element)) {
      return createQuickNavigateDocumentation(element);
    }
    return null;
  }

  @Override
  public @Nullable String generateDoc(@Nullable PsiElement element, @Nullable PsiElement originalElement) {
    return createQuickNavigateDocumentation(element);
  }

  @Override
  public @Nullable PsiElement getDocumentationElementForLink(@Nullable PsiManager psiManager, String link, @Nullable PsiElement context) {
    if (link.startsWith(GRAPHQL_DOC_PREFIX)) {
      return new GraphQLDocumentationPsiElement(context, link);
    }
    return super.getDocumentationElementForLink(psiManager, link, context);
  }

  @Override
  public Language getLanguage() {
    return GraphQLLanguage.INSTANCE;
  }

  private static final String GRAPHQL_DOC_PREFIX = GraphQLConstants.GraphQL;

  private static boolean isDocumentationSupported(@Nullable PsiElement element) {
    return element instanceof GraphQLElement;
  }

  private static @Nullable String createQuickNavigateDocumentation(@Nullable PsiElement element) {
    if (!isDocumentationSupported(element)) {
      return null;
    }

    GraphQLSchemaProvider typeRegistryService = GraphQLSchemaProvider.getInstance(element.getProject());
    GraphQLSchema schema = typeRegistryService.getSchemaInfo(element).getSchema();

    // TODO: remove a specific check for variables after refactoring them to be proper named elements with refactoring support
    if (!(element instanceof GraphQLNamedElement) && !(element instanceof GraphQLVariable)) {
      return null;
    }

    PsiElement parent = element.getParent();
    if (parent instanceof GraphQLTypeNameDefinition typeNameDefinition) {
      return getTypeDocumentation(element, schema, typeNameDefinition);
    }
    else if (parent instanceof GraphQLFieldDefinition fieldDefinition) {
      return getFieldDocumentation(schema, fieldDefinition);
    }
    else if (parent instanceof GraphQLInputValueDefinition inputValueDefinition) {
      return getArgumentDocumentation(schema, inputValueDefinition);
    }
    else if (parent instanceof GraphQLEnumValue enumValue) {
      return getEnumValueDocumentation(schema, enumValue);
    }
    else if (parent instanceof GraphQLDirectiveDefinition directiveDefinition) {
      return getDirectiveDocumentation(schema, directiveDefinition);
    }
    else if (parent instanceof GraphQLTypedOperationDefinition operationDefinition) {
      return getOperationDocumentation(operationDefinition);
    }
    else if (parent instanceof GraphQLVariableDefinition variableDefinition) {
      return getVariableDocumentation(variableDefinition);
    }
    else if (parent instanceof GraphQLFragmentDefinition fragmentDefinition) {
      return getFragmentDocumentation(fragmentDefinition);
    }
    return null;
  }

  private static @Nullable String getOperationDocumentation(GraphQLTypedOperationDefinition target) {
    String operationName = target.getName();
    if (operationName == null) return null;
    String operationType = target.getOperationType().getText();

    StringBuilder builder = new StringBuilder();
    builder.append(DocumentationMarkup.DEFINITION_START);
    builder.append(operationType);
    builder.append(" ");
    builder.append(operationName);
    builder.append(DocumentationMarkup.DEFINITION_END);

    appendDescription(builder, target);
    return builder.toString();
  }

  private static @Nullable String getVariableDocumentation(GraphQLVariableDefinition target) {
    String name = target.getVariable().getName();
    if (name == null) return null;
    GraphQLType type = target.getType();

    StringBuilder builder = new StringBuilder();
    builder.append(DocumentationMarkup.DEFINITION_START);
    builder.append("$").append(name);
    if (type != null) {
      builder.append(": ");
      builder.append(type.getText());
    }
    builder.append(DocumentationMarkup.DEFINITION_END);

    appendDescription(builder, target);
    return builder.toString();
  }

  private static @Nullable String getFragmentDocumentation(GraphQLFragmentDefinition target) {
    String name = target.getName();
    if (name == null) return null;
    GraphQLTypeCondition typeCondition = target.getTypeCondition();
    GraphQLTypeName typeName = typeCondition != null ? typeCondition.getTypeName() : null;
    String condition = typeName != null ? typeName.getName() : null;
    if (condition == null) return null;

    StringBuilder builder = new StringBuilder();
    builder.append(DocumentationMarkup.DEFINITION_START);
    builder.append("fragment ").append(name).append(" on ").append(condition);
    builder.append(DocumentationMarkup.DEFINITION_END);

    appendDescription(builder, target);
    return builder.toString();
  }

  private static @Nullable String getDirectiveDocumentation(GraphQLSchema schema, GraphQLDirectiveDefinition target) {
    GraphQLIdentifier directiveName = target.getNameIdentifier();
    if (directiveName == null) return null;
    GraphQLDirective schemaDirective = schema.getFirstDirective(directiveName.getText());
    if (schemaDirective == null) return null;

    StringBuilder builder = new StringBuilder();
    builder.append(DocumentationMarkup.DEFINITION_START);
    builder.append("@").append(schemaDirective.getName());
    if (schemaDirective.isRepeatable()) {
      builder.append(" ").append(DocumentationMarkup.GRAYED_START).append("(repeatable)").append(DocumentationMarkup.GRAYED_END);
    }
    builder.append(DocumentationMarkup.DEFINITION_END);

    appendDescription(builder, schemaDirective.getDescription());
    return builder.toString();
  }

  private static @Nullable String getEnumValueDocumentation(GraphQLSchema schema, GraphQLEnumValue target) {
    String enumName = GraphQLPsiUtil.findContainingTypeName(target);
    if (enumName == null) return null;
    if (!(schema.getType(enumName) instanceof GraphQLEnumType schemaType)) return null;
    String enumValueName = target.getName();

    StringBuilder builder = new StringBuilder();
    builder.append(DocumentationMarkup.DEFINITION_START);
    builder.append(enumName).append(".").append(enumValueName);
    builder.append(DocumentationMarkup.DEFINITION_END);

    for (GraphQLEnumValueDefinition enumValueDefinition : schemaType.getValues()) {
      if (Objects.equals(enumValueDefinition.getName(), enumValueName)) {
        String description = enumValueDefinition.getDescription();
        if (description == null) break;

        appendDescription(builder, description);
        break;
      }
    }
    return builder.toString();
  }

  private static @Nullable String getArgumentDocumentation(GraphQLSchema schema, GraphQLInputValueDefinition target) {
    // input value definition defines an argument on a field or a directive, or a field on an input type
    String inputValueName = target.getName();
    if (inputValueName == null) return null;
    PsiElement definition = PsiTreeUtil.getParentOfType(
      target,
      GraphQLFieldDefinition.class,
      GraphQLDirectiveDefinition.class,
      GraphQLInputObjectTypeDefinition.class,
      GraphQLInputObjectTypeExtensionDefinition.class
    );
    if (definition == null) return null;

    if (definition instanceof GraphQLFieldDefinition fieldDefinitionElement) {
      String typeName = GraphQLPsiUtil.findContainingTypeName(target);
      if (typeName == null) return null;
      com.intellij.lang.jsgraphql.types.schema.GraphQLType schemaType = schema.getType(typeName);
      if (!(schemaType instanceof GraphQLFieldsContainer fieldsContainer)) return null;
      List<com.intellij.lang.jsgraphql.types.schema.GraphQLFieldDefinition> fieldDefinitions = fieldsContainer.getFieldDefinitions();
      String fieldName = fieldDefinitionElement.getName();
      for (com.intellij.lang.jsgraphql.types.schema.GraphQLFieldDefinition fieldDefinition : fieldDefinitions) {
        if (Objects.equals(fieldDefinition.getName(), fieldName)) {
          for (GraphQLArgument argument : fieldDefinition.getArguments()) {
            if (Objects.equals(argument.getName(), inputValueName)) {
              return getArgumentDocumentation(inputValueName, argument);
            }
          }
        }
      }
    }
    else if (definition instanceof GraphQLDirectiveDefinition directiveDefinition) {
      GraphQLIdentifier directiveName = directiveDefinition.getNameIdentifier();
      if (directiveName == null) return null;
      GraphQLDirective schemaDirective = schema.getFirstDirective(directiveName.getText());
      if (schemaDirective == null) return null;
      for (GraphQLArgument argument : schemaDirective.getArguments()) {
        if (inputValueName.equals(argument.getName())) {
          return getArgumentDocumentation(inputValueName, argument);
        }
      }
    }
    else if (definition instanceof GraphQLInputObjectTypeDefinition || definition instanceof GraphQLInputObjectTypeExtensionDefinition) {
      String inputTypeName = GraphQLPsiUtil.findContainingTypeName(target);
      if (!(schema.getType(inputTypeName) instanceof GraphQLInputObjectType schemaType)) return null;
      for (GraphQLInputObjectField inputObjectField : schemaType.getFieldDefinitions()) {
        if (inputValueName.equals(inputObjectField.getName())) {
          GraphQLInputType type = inputObjectField.getType();
          StringBuilder builder = new StringBuilder();
          builder.append(DocumentationMarkup.DEFINITION_START);
          builder.append(GraphQLSchemaUtil.getTypeName(schemaType)).append(".");
          builder.append(inputValueName)
            .append(type != null ? ": " : "")
            .append(type != null ? GraphQLSchemaUtil.formatAsTypeReference(type) : "");
          builder.append(DocumentationMarkup.DEFINITION_END);

          appendDescription(builder, inputObjectField.getDescription());
          return builder.toString();
        }
      }
    }

    return null;
  }

  private static String getArgumentDocumentation(@Nullable String inputValueName, GraphQLArgument argument) {
    StringBuilder builder = new StringBuilder();
    builder.append(DocumentationMarkup.DEFINITION_START);
    GraphQLInputType argumentType = argument.getType();
    builder.append(inputValueName)
      .append(argumentType != null ? ": " : " ")
      .append(argumentType != null ? GraphQLSchemaUtil.formatAsTypeReference(argumentType) : "");
    builder.append(DocumentationMarkup.DEFINITION_END);

    appendDescription(builder, argument.getDescription());
    return builder.toString();
  }

  private static void appendDescription(StringBuilder receiver, GraphQLDescriptionAware target) {
    GraphQLDescription description = target.getDescription();
    if (description == null) return;
    appendDescription(receiver, description.getContent());
  }

  private static void appendDescription(StringBuilder receiver, @Nullable String description) {
    if (description == null) return;

    receiver.append(DocumentationMarkup.CONTENT_START)
      .append(GraphQLDocumentationMarkdownRenderer.getDescriptionAsHTML(description))
      .append(DocumentationMarkup.CONTENT_END);
  }

  private static @Nullable String getFieldDocumentation(GraphQLSchema schema, GraphQLFieldDefinition target) {
    GraphQLTypeSystemDefinition definition = PsiTreeUtil.getParentOfType(target, GraphQLTypeSystemDefinition.class);
    GraphQLNamedElement typeName = PsiTreeUtil.findChildOfType(definition, GraphQLNamedElement.class);
    if (typeName == null) return null;
    if (!(schema.getType(typeName.getName()) instanceof GraphQLFieldsContainer containerType)) return null;
    String fieldName = target.getName();
    if (fieldName == null) return null;
    com.intellij.lang.jsgraphql.types.schema.GraphQLFieldDefinition fieldDefinition = containerType.getFieldDefinition(fieldName);
    GraphQLOutputType type = fieldDefinition != null ? fieldDefinition.getType() : null;

    StringBuilder builder = new StringBuilder();
    builder.append(DocumentationMarkup.DEFINITION_START);
    builder.append(GraphQLSchemaUtil.getTypeName(containerType)).append(".");
    builder.append(fieldName);
    if (type != null) {
      builder.append(": ");
      builder.append(GraphQLSchemaUtil.formatAsTypeReference(type));
    }
    builder.append(DocumentationMarkup.DEFINITION_END);

    appendDescription(builder, fieldDefinition != null ? fieldDefinition.getDescription() : null);
    return builder.toString();
  }

  private static @Nullable String getTypeDocumentation(PsiElement targetIdentifier, GraphQLSchema schema, GraphQLTypeNameDefinition target) {
    if (!(targetIdentifier instanceof GraphQLNamedElement namedElement)) return null;
    com.intellij.lang.jsgraphql.types.schema.GraphQLType schemaType = schema.getType(namedElement.getName());
    if (schemaType == null) return null;
    StringBuilder builder = new StringBuilder();
    builder.append(DocumentationMarkup.DEFINITION_START);
    PsiElement keyword = PsiTreeUtil.prevVisibleLeaf(target);
    if (keyword != null) {
      builder.append(keyword.getText()).append(" ");
    }
    builder.append(targetIdentifier.getText());
    builder.append(DocumentationMarkup.DEFINITION_END);

    appendDescription(builder, GraphQLSchemaUtil.getTypeDescription(schemaType));
    return builder.toString();
  }
}
