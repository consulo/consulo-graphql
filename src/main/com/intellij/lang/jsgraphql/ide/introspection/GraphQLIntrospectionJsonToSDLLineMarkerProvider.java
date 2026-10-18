/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 *
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.introspection;

import com.intellij.json.JsonLanguage;
import com.intellij.json.psi.JsonArray;
import com.intellij.json.psi.JsonObject;
import com.intellij.json.psi.JsonProperty;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import consulo.annotation.access.RequiredReadAction;
import consulo.annotation.component.ExtensionImpl;
import consulo.codeEditor.markup.GutterIconRenderer;
import consulo.language.Language;
import consulo.language.editor.Pass;
import consulo.language.editor.gutter.LineMarkerInfo;
import consulo.language.editor.gutter.LineMarkerProvider;
import consulo.language.psi.PsiElement;
import consulo.language.psi.SmartPointerManager;
import consulo.language.psi.SmartPsiElementPointer;
import consulo.language.psi.util.PsiTreeUtil;
import consulo.platform.base.icon.PlatformIconGroup;
import consulo.project.Project;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

/**
 * Line marker which shows an action to turn a GraphQL Introspection JSON result into a GraphQL schema expressed in GraphQL SDL.
 */
@ExtensionImpl
public final class GraphQLIntrospectionJsonToSDLLineMarkerProvider implements LineMarkerProvider {
  @RequiredReadAction
  @Override
  public @Nullable LineMarkerInfo<?> getLineMarkerInfo(PsiElement element) {
    VirtualFile virtualFile = element.isValid() ? element.getContainingFile().getVirtualFile() : null;
    if (virtualFile != null && !virtualFile.isInLocalFileSystem()) {
      // skip in-memory JSON files such as the query result viewer
      return null;
    }
    if (!(element instanceof JsonProperty jsonProperty)) {
      return null;
    }
    Project project = element.getProject();
    JsonProperty parentProperty = PsiTreeUtil.getParentOfType(element, JsonProperty.class);
    if (parentProperty != null && !"data".equals(parentProperty.getName())) {
      return null;
    }

    // top level property or inside data property
    String propertyName = jsonProperty.getName();
    if (!"__schema".equals(propertyName) || !(jsonProperty.getValue() instanceof JsonObject)) {
      return null;
    }

    for (JsonProperty property : ((JsonObject)jsonProperty.getValue()).getPropertyList()) {
      if ("types".equals(property.getName()) && property.getValue() instanceof JsonArray) {
        SmartPsiElementPointer<PsiElement> pointer = SmartPointerManager.createPointer(element);
        // likely a GraphQL schema with a { __schema: { types: [] } }
        Runnable generateAction = new GraphQLConvertJsonIntrospectionToSdlCommand(project, pointer);

        PsiElement anchor = jsonProperty.getNameElement().getFirstChild();
        if (anchor == null) return null;

        return new LineMarkerInfo<>(
          anchor,
          anchor.getTextRange(),
          PlatformIconGroup.actionsExecute(),
          Pass.LINE_MARKERS,
          o -> GraphQLLocalize.graphqlLineMarkerGenerateSchemaFile().get(),
          (evt, elt) -> generateAction.run(),
          GutterIconRenderer.Alignment.CENTER
        );
      }
    }
    return null;
  }

  @Override
  public Language getLanguage() {
    return JsonLanguage.INSTANCE;
  }
}
