/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 *
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.introspection.editor.json;

import com.intellij.json.JsonLanguage;
import com.intellij.json.psi.JsonArray;
import com.intellij.json.psi.JsonFile;
import com.intellij.json.psi.JsonObject;
import com.intellij.json.psi.JsonProperty;
import com.intellij.json.psi.JsonStringLiteral;
import com.intellij.json.psi.JsonValue;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigConstants;
import com.intellij.lang.jsgraphql.ide.config.loader.GraphQLConfigKeys;
import com.intellij.lang.jsgraphql.ide.introspection.GraphQLIntrospectionUtil;
import consulo.annotation.access.RequiredReadAction;
import consulo.annotation.component.ExtensionImpl;
import consulo.language.Language;
import consulo.language.editor.gutter.LineMarkerInfo;
import consulo.language.editor.gutter.LineMarkerProvider;
import consulo.language.psi.PsiElement;
import consulo.util.io.URLUtil;
import consulo.util.lang.StringUtil;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

import java.util.List;

@ExtensionImpl
public class GraphQLIntrospectionJsonLineMarkerProvider implements LineMarkerProvider {
  @RequiredReadAction
  @Override
  public @Nullable LineMarkerInfo<?> getLineMarkerInfo(PsiElement element) {
    if (!(element.getContainingFile() instanceof JsonFile file)) {
      return null;
    }
    VirtualFile virtualFile = file.getVirtualFile();
    if (virtualFile == null) {
      return null;
    }
    if (!GraphQLConfigConstants.CONFIG_NAMES.contains(virtualFile.getName()) || virtualFile.getName().equals("package.json")) {
      return null;
    }

    JsonProperty schemaProperty = getParentPropertyWithName(element, GraphQLConfigKeys.SCHEMA);
    if (schemaProperty != null) {
      return createSchemaMarker(element, schemaProperty, virtualFile);
    }
    else {
      return createEndpointMarker(element, virtualFile);
    }
  }

  @RequiredReadAction
  private @Nullable LineMarkerInfo<?> createSchemaMarker(@Nullable PsiElement element,
                                                         JsonProperty schemaProperty,
                                                         VirtualFile virtualFile) {
    boolean isRoot = isRootProperty(schemaProperty);
    String projectName = !isRoot ? findProjectName(schemaProperty) : null;
    if (!isRoot && StringUtil.isEmptyOrSpaces(projectName)) {
      return null;
    }

    if (element instanceof JsonObject jsonObject) {
      List<JsonProperty> propertyList = jsonObject.getPropertyList();
      return createForSchemaObject(propertyList.isEmpty() ? null : propertyList.get(0), virtualFile, projectName);
    }
    else if (element instanceof JsonStringLiteral stringLiteral) {
      return createForSchemaString(stringLiteral, virtualFile, projectName);
    }
    else {
      return null;
    }
  }

  @RequiredReadAction
  private @Nullable LineMarkerInfo<?> createForSchemaObject(@Nullable JsonProperty property,
                                                            VirtualFile virtualFile,
                                                            @Nullable String projectName) {
    if (property == null) {
      return null;
    }
    String name = property.getName();
    if (!URLUtil.canContainUrl(name)) {
      return null;
    }
    return GraphQLIntrospectionUtil.createIntrospectionLineMarker(property.getProject(), name, virtualFile, projectName, property);
  }

  @RequiredReadAction
  private @Nullable LineMarkerInfo<?> createForSchemaString(JsonStringLiteral element,
                                                            VirtualFile virtualFile,
                                                            @Nullable String projectName) {
    String textValue = element.getValue();
    if (textValue.startsWith("${") || URLUtil.canContainUrl(textValue)) {
      return GraphQLIntrospectionUtil.createIntrospectionLineMarker(element.getProject(), textValue, virtualFile, projectName, element);
    }
    else {
      return null;
    }
  }

  @RequiredReadAction
  private @Nullable LineMarkerInfo<?> createEndpointMarker(@Nullable PsiElement element, VirtualFile virtualFile) {
    if (!(element instanceof JsonProperty property)) {
      return null;
    }
    JsonProperty endpointsProperty = getParentPropertyWithName(property, GraphQLConfigKeys.EXTENSION_ENDPOINTS);
    if (endpointsProperty == null) {
      return null;
    }
    JsonProperty extensionsProperty = getParentPropertyWithName(endpointsProperty, GraphQLConfigKeys.EXTENSIONS);
    if (extensionsProperty == null) {
      return null;
    }

    boolean isRoot = isRootProperty(extensionsProperty);
    String projectName = !isRoot ? findProjectName(extensionsProperty) : null;
    if (!isRoot && StringUtil.isEmptyOrSpaces(projectName)) {
      return null;
    }

    JsonValue value = property.getValue();
    boolean isValidEndpoint;
    if (value instanceof JsonStringLiteral) {
      isValidEndpoint = true;
    }
    else if (value instanceof JsonObject jsonObject) {
      JsonProperty urlProperty = jsonObject.findProperty(GraphQLConfigKeys.EXTENSION_ENDPOINT_URL);
      isValidEndpoint = urlProperty != null && urlProperty.getValue() instanceof JsonStringLiteral;
    }
    else {
      isValidEndpoint = false;
    }

    if (isValidEndpoint) {
      return GraphQLIntrospectionUtil.createIntrospectionLineMarker(
        property.getProject(), property.getName(), virtualFile, projectName, property
      );
    }
    else {
      return null;
    }
  }

  @RequiredReadAction
  private static @Nullable String findProjectName(JsonProperty extensionsProperty) {
    JsonProperty projectNameCandidate = getParentProperty(extensionsProperty);
    JsonProperty projects = getParentPropertyWithName(projectNameCandidate, GraphQLConfigKeys.PROJECTS);
    return isRootProperty(projects) && projectNameCandidate != null ? projectNameCandidate.getName() : null;
  }

  @RequiredReadAction
  private static @Nullable JsonProperty getParentPropertyWithName(@Nullable PsiElement element, String name) {
    JsonProperty property = getParentProperty(element);
    return property != null && name.equals(property.getName()) ? property : null;
  }

  @RequiredReadAction
  private static @Nullable JsonProperty getParentProperty(@Nullable PsiElement element) {
    PsiElement parent = element != null ? element.getParent() : null;
    if (parent instanceof JsonObject || parent instanceof JsonArray) {
      parent = parent.getParent();
    }
    return parent instanceof JsonProperty property ? property : null;
  }

  @RequiredReadAction
  private static boolean isRootProperty(@Nullable PsiElement element) {
    PsiElement parent = element != null ? element.getParent() : null;
    return parent instanceof JsonObject && parent.getParent() instanceof JsonFile;
  }

  @Override
  public Language getLanguage() {
    return JsonLanguage.INSTANCE;
  }
}
