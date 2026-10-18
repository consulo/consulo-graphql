package com.intellij.lang.jsgraphql.ide.introspection;

import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigProvider;
import com.intellij.lang.jsgraphql.ide.config.env.GraphQLEnvironmentSnapshot;
import com.intellij.lang.jsgraphql.ide.config.env.GraphQLEnvironmentVariablesDialog;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLConfig;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLConfigEndpoint;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLProjectConfig;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import consulo.annotation.access.RequiredReadAction;
import consulo.codeEditor.markup.GutterIconRenderer;
import consulo.document.Document;
import consulo.language.editor.Pass;
import consulo.language.editor.gutter.LineMarkerInfo;
import consulo.language.psi.PsiElement;
import consulo.language.psi.util.PsiTreeUtil;
import consulo.platform.base.icon.PlatformIconGroup;
import consulo.project.Project;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.util.concurrent.coroutine.CoroutineException;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

import java.io.UncheckedIOException;
import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;

public final class GraphQLIntrospectionUtil {
  private GraphQLIntrospectionUtil() {
  }

  public static boolean isJsonSchemaCandidate(@Nullable Document document) {
    return document != null && document.getText().contains("__schema");
  }

  @RequiredReadAction
  public static @Nullable LineMarkerInfo<?> createIntrospectionLineMarker(Project project,
                                                                          String endpointNameCandidate,
                                                                          VirtualFile virtualFile,
                                                                          @Nullable String projectName,
                                                                          PsiElement element) {
    String endpointName = endpointNameCandidate.trim();
    if (endpointName.isBlank()) {
      return null;
    }
    GraphQLConfigProvider configProvider = GraphQLConfigProvider.getInstance(project);
    if (configProvider.isCachedConfigOutdated(virtualFile)) {
      return null;
    }
    GraphQLConfig config = configProvider.getForConfigFile(virtualFile);
    if (config == null) {
      return null;
    }
    GraphQLProjectConfig projectConfig = config.findProject(projectName);
    if (projectConfig == null) {
      return null;
    }
    GraphQLConfigEndpoint endpoint = null;
    for (GraphQLConfigEndpoint candidate : projectConfig.getEndpoints()) {
      if (Objects.equals(candidate.getKey(), endpointName)) {
        endpoint = candidate;
        break;
      }
    }
    if (endpoint == null) {
      return null;
    }

    GraphQLConfigEndpoint foundEndpoint = endpoint;
    PsiElement anchor = PsiTreeUtil.getDeepestFirst(element);
    return new LineMarkerInfo<>(
      anchor,
      anchor.getTextRange(),
      PlatformIconGroup.actionsExecute(),
      Pass.LINE_MARKERS,
      o -> GraphQLLocalize.graphqlIntrospectionRunQuery().get(),
      (e, elt) -> GraphQLIntrospectionService.getInstance(project).performIntrospectionQuery(foundEndpoint),
      GutterIconRenderer.Alignment.CENTER
    );
  }

  @RequiredUIAccess
  public static @Nullable GraphQLConfigEndpoint promptForEnvVariables(Project project, @Nullable GraphQLConfigEndpoint endpoint) {
    if (endpoint == null) {
      return null;
    }

    GraphQLEnvironmentSnapshot environment = endpoint.getEnvironment();
    Collection<String> usedVariables = endpoint.getUsedVariables();
    boolean hasMissingVariableValues = environment.hasMissingValues(usedVariables);
    if (hasMissingVariableValues) {
      GraphQLEnvironmentVariablesDialog variableDialog =
        new GraphQLEnvironmentVariablesDialog(project, environment, endpoint.getDir(), true, usedVariables);
      if (!variableDialog.showAndGet()) {
        return null;
      }
    }

    return endpoint.withUpdatedEnvironment();
  }

  public static int getErrorCountFromResponse(Map<String, Object> introspection) {
    Object errors = introspection.get("errors");
    return errors instanceof Collection<?> collection ? collection.size() : 0;
  }

  public static Throwable unwrapError(Throwable error) {
    Throwable current = error;
    while ((current instanceof CompletionException ||
            current instanceof ExecutionException ||
            current instanceof CoroutineException ||
            current instanceof UncheckedIOException) && current.getCause() != null) {
      current = current.getCause();
    }
    return current;
  }
}
