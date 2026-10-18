package com.intellij.graphql.yaml;

import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigConstants;
import com.intellij.lang.jsgraphql.ide.config.loader.GraphQLConfigKeys;
import com.intellij.lang.jsgraphql.ide.introspection.GraphQLIntrospectionUtil;
import consulo.annotation.access.RequiredReadAction;
import consulo.annotation.component.ExtensionImpl;
import consulo.language.Language;
import consulo.language.editor.gutter.LineMarkerInfo;
import consulo.language.editor.gutter.LineMarkerProvider;
import consulo.language.psi.PsiElement;
import consulo.language.psi.util.PsiTreeUtil;
import consulo.util.io.URLUtil;
import consulo.util.lang.StringUtil;
import consulo.virtualFileSystem.VirtualFile;
import org.jetbrains.yaml.YAMLLanguage;
import org.jetbrains.yaml.psi.YAMLDocument;
import org.jetbrains.yaml.psi.YAMLFile;
import org.jetbrains.yaml.psi.YAMLKeyValue;
import org.jetbrains.yaml.psi.YAMLMapping;
import org.jetbrains.yaml.psi.YAMLScalar;
import org.jetbrains.yaml.psi.YAMLSequence;
import org.jetbrains.yaml.psi.YAMLSequenceItem;
import org.jetbrains.yaml.psi.YAMLValue;
import org.jspecify.annotations.Nullable;

import java.util.Iterator;

@ExtensionImpl
public class GraphQLIntrospectionYamlLineMarkerProvider implements LineMarkerProvider {
  @RequiredReadAction
  @Override
  public @Nullable LineMarkerInfo<?> getLineMarkerInfo(PsiElement element) {
    if (!(element.getContainingFile() instanceof YAMLFile file)) {
      return null;
    }
    VirtualFile virtualFile = file.getVirtualFile();
    if (virtualFile == null) {
      return null;
    }
    if (!GraphQLConfigConstants.MODERN_CONFIG_NAMES.contains(virtualFile.getName())) {
      return null;
    }

    if (element instanceof YAMLSequenceItem || element instanceof YAMLScalar) {
      return createRemoteSchemaMarker(element, virtualFile);
    }
    else if (element instanceof YAMLKeyValue keyValue) {
      return createEndpointMarker(keyValue, virtualFile);
    }
    else {
      return null;
    }
  }

  @RequiredReadAction
  private @Nullable LineMarkerInfo<?> createRemoteSchemaMarker(PsiElement element, VirtualFile virtualFile) {
    YAMLKeyValue schemaKeyValue = getParentKeyValueWithName(element, GraphQLConfigKeys.SCHEMA);
    if (schemaKeyValue == null) {
      return null;
    }
    boolean isRoot = isRootKeyValue(schemaKeyValue);
    String projectName = !isRoot ? findProjectName(schemaKeyValue) : null;
    if (!isRoot && StringUtil.isEmptyOrSpaces(projectName)) {
      return null;
    }

    // schema:
    //   - https://url.com:
    //       headers:
    //         Authorization: ${TOKEN}
    if (element instanceof YAMLSequenceItem sequenceItem) {
      if (sequenceItem.getValue() instanceof YAMLMapping mapping) {
        Iterator<YAMLKeyValue> keyValues = mapping.getKeyValues().iterator();
        return createForSchemaObject(keyValues.hasNext() ? keyValues.next() : null, virtualFile, projectName);
      }
      return null;
    }

    // schema: https://url.com
    // or
    // schema:
    //   - https://url.com
    if (element instanceof YAMLScalar scalar) {
      return createForSchemaScalar(scalar, virtualFile, projectName);
    }

    return null;
  }

  @RequiredReadAction
  private @Nullable String findProjectName(PsiElement element) {
    YAMLKeyValue projectNameCandidate = getParentKeyValue(element);
    YAMLKeyValue projectsKeyValue = getParentKeyValueWithName(projectNameCandidate, GraphQLConfigKeys.PROJECTS);
    if (isRootKeyValue(projectsKeyValue)) {
      return projectNameCandidate != null ? projectNameCandidate.getKeyText() : null;
    }
    else {
      return null;
    }
  }

  @RequiredReadAction
  private @Nullable LineMarkerInfo<?> createForSchemaObject(@Nullable YAMLKeyValue keyValue,
                                                            VirtualFile virtualFile,
                                                            @Nullable String projectName) {
    if (keyValue == null) {
      return null;
    }
    String keyText = keyValue.getKeyText();
    if (!URLUtil.canContainUrl(keyText)) {
      return null;
    }
    return GraphQLIntrospectionUtil.createIntrospectionLineMarker(keyValue.getProject(), keyText, virtualFile, projectName, keyValue);
  }

  @RequiredReadAction
  private @Nullable LineMarkerInfo<?> createForSchemaScalar(YAMLScalar scalar,
                                                            VirtualFile virtualFile,
                                                            @Nullable String projectName) {
    String textValue = scalar.getTextValue();
    if (textValue.startsWith("${") || URLUtil.canContainUrl(textValue)) {
      return GraphQLIntrospectionUtil.createIntrospectionLineMarker(scalar.getProject(), textValue, virtualFile, projectName, scalar);
    }
    else {
      return null;
    }
  }

  @RequiredReadAction
  private @Nullable LineMarkerInfo<?> createEndpointMarker(YAMLKeyValue keyValue, VirtualFile virtualFile) {
    YAMLKeyValue endpointsKeyValue = getParentKeyValueWithName(keyValue, GraphQLConfigKeys.EXTENSION_ENDPOINTS);
    if (endpointsKeyValue == null) {
      return null;
    }
    YAMLKeyValue extensionsKeyValue = getParentKeyValueWithName(endpointsKeyValue, GraphQLConfigKeys.EXTENSIONS);
    if (extensionsKeyValue == null) {
      return null;
    }

    boolean isRoot = isRootKeyValue(extensionsKeyValue);
    String projectName = !isRoot ? findProjectName(extensionsKeyValue) : null;
    if (!isRoot && StringUtil.isEmptyOrSpaces(projectName)) {
      return null;
    }

    YAMLValue value = keyValue.getValue();
    boolean isValidEndpoint;
    if (value instanceof YAMLScalar) {
      isValidEndpoint = true;
    }
    else if (value instanceof YAMLMapping mapping) {
      YAMLKeyValue urlKeyValue = mapping.getKeyValueByKey(GraphQLConfigKeys.EXTENSION_ENDPOINT_URL);
      isValidEndpoint = urlKeyValue != null && urlKeyValue.getValue() instanceof YAMLScalar;
    }
    else {
      isValidEndpoint = false;
    }

    if (isValidEndpoint) {
      return GraphQLIntrospectionUtil.createIntrospectionLineMarker(
        keyValue.getProject(), keyValue.getKeyText(), virtualFile, projectName, keyValue
      );
    }
    else {
      return null;
    }
  }

  @RequiredReadAction
  private static @Nullable YAMLKeyValue getParentKeyValueWithName(@Nullable PsiElement element, String name) {
    YAMLKeyValue keyValue = getParentKeyValue(element);
    return keyValue != null && name.equals(keyValue.getKeyText()) ? keyValue : null;
  }

  private static @Nullable YAMLKeyValue getParentKeyValue(@Nullable PsiElement element) {
    PsiElement parent = PsiTreeUtil.skipParentsOfType(
      element,
      YAMLMapping.class,
      YAMLSequenceItem.class,
      YAMLSequence.class
    );
    return parent instanceof YAMLKeyValue keyValue ? keyValue : null;
  }

  @RequiredReadAction
  private static boolean isRootKeyValue(@Nullable PsiElement element) {
    PsiElement parent = element != null ? element.getParent() : null;
    return parent instanceof YAMLMapping && parent.getParent() instanceof YAMLDocument;
  }

  @Override
  public Language getLanguage() {
    return YAMLLanguage.INSTANCE;
  }
}
