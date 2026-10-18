/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.highlighting;

import com.intellij.lang.jsgraphql.GraphQLConstants;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import consulo.annotation.component.ExtensionImpl;
import consulo.colorScheme.TextAttributesKey;
import consulo.colorScheme.setting.AttributesDescriptor;
import consulo.colorScheme.setting.ColorDescriptor;
import consulo.language.editor.colorScheme.setting.ColorSettingsPage;
import consulo.language.editor.highlight.SyntaxHighlighter;
import consulo.localize.LocalizeValue;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

@ExtensionImpl
public final class GraphQLColorSettingsPage implements ColorSettingsPage {
  private static final AttributesDescriptor[] DESCRIPTORS = new AttributesDescriptor[]{
    new AttributesDescriptor(
      GraphQLLocalize.graphqlAttributeDescriptorKeyword(), GraphQLSyntaxHighlighter.KEYWORD),
    new AttributesDescriptor(
      GraphQLLocalize.graphqlAttributeDescriptorNumber(), GraphQLSyntaxHighlighter.NUMBER),
    new AttributesDescriptor(
      GraphQLLocalize.graphqlAttributeDescriptorString(), GraphQLSyntaxHighlighter.STRING),
    new AttributesDescriptor(
      GraphQLLocalize.graphqlAttributeDescriptorComment(), GraphQLSyntaxHighlighter.COMMENT),
    new AttributesDescriptor(
      GraphQLLocalize.graphqlAttributeDescriptorOperationDefinition(), GraphQLSyntaxAnnotator.OPERATION_DEFINITION),
    new AttributesDescriptor(
      GraphQLLocalize.graphqlAttributeDescriptorFragmentDefinition(), GraphQLSyntaxAnnotator.FRAGMENT_DEFINITION),
    new AttributesDescriptor(
      GraphQLLocalize.graphqlAttributeDescriptorFragmentSpread(), GraphQLSyntaxAnnotator.FRAGMENT_SPREAD),
    new AttributesDescriptor(
      GraphQLLocalize.graphqlAttributeDescriptorFieldName(), GraphQLSyntaxAnnotator.FIELD_NAME),
    new AttributesDescriptor(
      GraphQLLocalize.graphqlAttributeDescriptorFieldAlias(), GraphQLSyntaxAnnotator.FIELD_ALIAS),
    new AttributesDescriptor(
      GraphQLLocalize.graphqlAttributeDescriptorParameter(), GraphQLSyntaxAnnotator.PARAMETER),
    new AttributesDescriptor(
      GraphQLLocalize.graphqlAttributeDescriptorArgument(), GraphQLSyntaxAnnotator.ARGUMENT),
    new AttributesDescriptor(
      GraphQLLocalize.graphqlAttributeDescriptorObjectField(), GraphQLSyntaxAnnotator.OBJECT_FIELD),
    new AttributesDescriptor(
      GraphQLLocalize.graphqlAttributeDescriptorVariableDefinition(), GraphQLSyntaxAnnotator.VARIABLE_DEFINITION),
    new AttributesDescriptor(
      GraphQLLocalize.graphqlAttributeDescriptorVariable(), GraphQLSyntaxAnnotator.VARIABLE),
    new AttributesDescriptor(
      GraphQLLocalize.graphqlAttributeDescriptorTypeName(), GraphQLSyntaxAnnotator.TYPE_NAME),
    new AttributesDescriptor(
      GraphQLLocalize.graphqlAttributeDescriptorConstant(), GraphQLSyntaxAnnotator.CONSTANT),
    new AttributesDescriptor(
      GraphQLLocalize.graphqlAttributeDescriptorDirective(), GraphQLSyntaxAnnotator.DIRECTIVE),
    new AttributesDescriptor(
      GraphQLLocalize.graphqlAttributeDescriptorUnusedFragment(), GraphQLSyntaxAnnotator.UNUSED_FRAGMENT),
  };

  private static final Map<String, TextAttributesKey> TAG_TO_DESCRIPTOR_MAP = new HashMap<>();

  static {
    TAG_TO_DESCRIPTOR_MAP.put("operationDefinition", GraphQLSyntaxAnnotator.OPERATION_DEFINITION);
    TAG_TO_DESCRIPTOR_MAP.put("fragmentDefinition", GraphQLSyntaxAnnotator.FRAGMENT_DEFINITION);
    TAG_TO_DESCRIPTOR_MAP.put("fragmentSpread", GraphQLSyntaxAnnotator.FRAGMENT_SPREAD);
    TAG_TO_DESCRIPTOR_MAP.put("fieldName", GraphQLSyntaxAnnotator.FIELD_NAME);
    TAG_TO_DESCRIPTOR_MAP.put("fieldAlias", GraphQLSyntaxAnnotator.FIELD_ALIAS);
    TAG_TO_DESCRIPTOR_MAP.put("parameter", GraphQLSyntaxAnnotator.PARAMETER);
    TAG_TO_DESCRIPTOR_MAP.put("argument", GraphQLSyntaxAnnotator.ARGUMENT);
    TAG_TO_DESCRIPTOR_MAP.put("objectField", GraphQLSyntaxAnnotator.OBJECT_FIELD);
    TAG_TO_DESCRIPTOR_MAP.put("variableDefinition", GraphQLSyntaxAnnotator.VARIABLE_DEFINITION);
    TAG_TO_DESCRIPTOR_MAP.put("variable", GraphQLSyntaxAnnotator.VARIABLE);
    TAG_TO_DESCRIPTOR_MAP.put("typeName", GraphQLSyntaxAnnotator.TYPE_NAME);
    TAG_TO_DESCRIPTOR_MAP.put("constant", GraphQLSyntaxAnnotator.CONSTANT);
    TAG_TO_DESCRIPTOR_MAP.put("directive", GraphQLSyntaxAnnotator.DIRECTIVE);
    TAG_TO_DESCRIPTOR_MAP.put("string", GraphQLSyntaxHighlighter.STRING);
  }

  @Override
  public SyntaxHighlighter getHighlighter() {
    return new GraphQLSyntaxHighlighter();
  }

  @Override
  public String getDemoText() {
    return """
      # Comment

      query <operationDefinition>Hero</operationDefinition>(<variableDefinition>$episode</variableDefinition>: <typeName>Episode</typeName>!, <variableDefinition>$withFriends</variableDefinition>: <typeName>Boolean</typeName>!) {
        <fieldName>hero</fieldName>(<argument>episode</argument>: <variable>$episode</variable>) {
          <fieldName>name</fieldName>
          ...<fragmentSpread>HeroDetails</fragmentSpread>
          <fieldAlias>acquaintances</fieldAlias>: <fieldName>friends</fieldName> <directive>@include</directive>(<argument>if</argument>: <variable>$withFriends</variable>) {
            <fieldName>name</fieldName>
          }
        }
      }

      fragment <fragmentDefinition>HeroDetails</fragmentDefinition> on <typeName>Character</typeName> {
        <fieldName>name</fieldName>
        ... on <typeName>Human</typeName> {
          <fieldName>height</fieldName>(<argument>unit</argument>: <constant>METER</constant>)
        }
        ... on <typeName>Droid</typeName> {
          <fieldName>primaryFunction</fieldName>
        }
      }

      mutation <typeName>CreateUser</typeName> {
          <fieldName>createUser</fieldName>(<argument>userInput</argument>: {
              <objectField>name</objectField>: <string>"John"</string>
              <objectField>friends</objectField>: [{ <objectField>name</objectField>: <string>"Bob"</string> }]
          })
      }

      type <typeName>Mutation</typeName> {
          <fieldName>createUser</fieldName>(<parameter>id</parameter>: <typeName>String</typeName>, <parameter>userInput</parameter>: <typeName>UserInput</typeName>): <typeName>ID</typeName>
      }""";
  }

  @Override
  public @Nullable Map<String, TextAttributesKey> getAdditionalHighlightingTagToDescriptorMap() {
    return TAG_TO_DESCRIPTOR_MAP;
  }

  @Override
  public AttributesDescriptor[] getAttributeDescriptors() {
    return DESCRIPTORS;
  }

  @Override
  public ColorDescriptor[] getColorDescriptors() {
    return ColorDescriptor.EMPTY_ARRAY;
  }

  @Override
  public LocalizeValue getDisplayName() {
    return LocalizeValue.of(GraphQLConstants.GraphQL);
  }
}
