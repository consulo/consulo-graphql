package com.intellij.lang.jsgraphql.ide.introspection;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.intellij.lang.jsgraphql.GraphQLConcurrencyUtil;
import com.intellij.lang.jsgraphql.GraphQLSettings;
import com.intellij.lang.jsgraphql.GraphQLUtil;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLConfigEndpoint;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLSchemaPointer;
import com.intellij.lang.jsgraphql.ide.notifications.GraphQLNotificationUtil;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ServiceAPI;
import consulo.annotation.component.ServiceImpl;
import consulo.application.progress.ProgressBuilderFactory;
import consulo.component.ProcessCanceledException;
import consulo.logging.Logger;
import consulo.project.Project;
import consulo.util.concurrent.coroutine.Coroutine;
import consulo.util.concurrent.coroutine.step.CodeExecution;
import consulo.util.concurrent.coroutine.step.CompletableFutureStep;
import consulo.util.io.FileUtil;
import consulo.virtualFileSystem.VirtualFile;
import consulo.virtualFileSystem.VirtualFileManager;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.EnumSet;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;

import static com.intellij.lang.jsgraphql.ide.introspection.GraphQLIntrospectionQuery.INTROSPECTION_SCHEMA_CAPABILITIES_QUERY;
import static com.intellij.lang.jsgraphql.ide.introspection.GraphQLIntrospectionQuery.buildIntrospectionQueryFromTemplate;
import static com.intellij.lang.jsgraphql.ide.introspection.GraphQLQueryClient.parseResponseJson;
import static com.intellij.lang.jsgraphql.ide.introspection.GraphQLQueryClient.prepareQueryPayload;
import static com.intellij.lang.jsgraphql.ide.introspection.GraphQLSchemaCapability.DIRECTIVE_IS_REPEATABLE;
import static com.intellij.lang.jsgraphql.ide.introspection.GraphQLSchemaCapability.INCLUDE_DEPRECATED_DIRECTIVE_ARGS;
import static com.intellij.lang.jsgraphql.ide.introspection.GraphQLSchemaCapability.INCLUDE_DEPRECATED_FIELD_ARGS;
import static com.intellij.lang.jsgraphql.ide.introspection.GraphQLSchemaCapability.INCLUDE_DEPRECATED_INPUT_FIELDS;
import static com.intellij.lang.jsgraphql.ide.introspection.GraphQLSchemaCapability.INPUT_VALUE_DEFAULT_VALUE;
import static com.intellij.lang.jsgraphql.ide.introspection.GraphQLSchemaCapability.INPUT_VALUE_DEPRECATION_REASON;
import static com.intellij.lang.jsgraphql.ide.introspection.GraphQLSchemaCapability.INPUT_VALUE_IS_DEPRECATED;
import static com.intellij.lang.jsgraphql.ide.introspection.GraphQLSchemaCapability.SPECIFIED_BY_URL;

@ServiceAPI(ComponentScope.PROJECT)
@ServiceImpl
@Singleton
public final class GraphQLIntrospectionQueryExecutor {
  private static final Logger LOG = Logger.getInstance(GraphQLIntrospectionQueryExecutor.class);

  private static final String INTROSPECTION_CUSTOM_QUERY = "";

  private final Project myProject;
  private final ProgressBuilderFactory myProgressBuilderFactory;

  @Inject
  public GraphQLIntrospectionQueryExecutor(Project project, ProgressBuilderFactory progressBuilderFactory) {
    myProject = project;
    myProgressBuilderFactory = progressBuilderFactory;
  }

  public static GraphQLIntrospectionQueryExecutor getInstance(Project project) {
    return project.getInstance(GraphQLIntrospectionQueryExecutor.class);
  }

  public void runIntrospectionQuery(GraphQLConfigEndpoint endpoint) {
    runIntrospectionQuery(endpoint, null);
  }

  /**
   * Note: {@link GraphQLIntrospectionService#performIntrospectionQuery}
   * is the preferred method for handling user-initiated introspection queries.
   * Use it instead of direct query execution.
   */
  public void runIntrospectionQuery(GraphQLConfigEndpoint endpoint, @Nullable Runnable retry) {
    myProgressBuilderFactory.newProgressBuilder(myProject, GraphQLLocalize.graphqlProgressExecutingIntrospectionQuery())
      .execute(myProject.getUIAccess(), () -> Coroutine
        .first(CodeExecution.<Object, CompletableFuture<?>>apply(ignored -> executeIntrospectionQuery(endpoint, retry)))
        .then(CompletableFutureStep.<CompletableFuture<?>, Object>await(output -> output.<Object>thenApply(result -> result))))
      .whenComplete((result, error) -> {
        if (error != null) {
          Throwable cause = GraphQLIntrospectionUtil.unwrapError(error);
          if (!(cause instanceof ProcessCanceledException) && !GraphQLConcurrencyUtil.isCancellation(cause)) {
            LOG.error(cause);
          }
        }
      });
  }

  private CompletableFuture<?> executeIntrospectionQuery(GraphQLConfigEndpoint endpoint, @Nullable Runnable retry) {
    GraphQLSchemaPointer schemaPointer = endpoint.getSchemaPointer();
    String schemaPath = schemaPointer != null ? schemaPointer.getOutputPath() : null;
    if (schemaPath == null) {
      LOG.warn("Schema path is null, unable to run introspection query");
      return CompletableFuture.completedFuture(null);
    }
    EnumSet<GraphQLSchemaCapability> capabilities = detectSchemaCapabilities(endpoint, retry);
    if (capabilities == null) {
      String url = endpoint.getUrl();
      LOG.warn("Unable to request schema capabilities for endpoint '" + (url != null ? url : "null") + "'");
      return CompletableFuture.completedFuture(null);
    }
    String introspectionQuery = composeIntrospectionQuery(capabilities);
    GraphQLQueryClient queryRunner = GraphQLQueryClient.getInstance(myProject);
    String rawIntrospectionResponse = queryRunner.sendRequest(endpoint, prepareQueryPayload(introspectionQuery), retry);
    if (rawIntrospectionResponse == null) {
      return CompletableFuture.completedFuture(null);
    }
    GraphQLIntrospectionService.IntrospectionOutput parsedIntrospection =
      GraphQLIntrospectionService.parseIntrospectionOutput(myProject, endpoint, schemaPath, rawIntrospectionResponse);
    if (parsedIntrospection == null) {
      return CompletableFuture.completedFuture(null);
    }
    return createIntrospectionOutput(schemaPath, parsedIntrospection, endpoint, rawIntrospectionResponse);
  }

  private @Nullable EnumSet<GraphQLSchemaCapability> detectSchemaCapabilities(GraphQLConfigEndpoint endpoint, @Nullable Runnable retry) {
    return switch (getCapabilitiesDetectionStrategy()) {
      case ADAPTIVE -> fetchSchemaCapabilitiesFromServer(endpoint, retry);
      case LATEST -> EnumSet.allOf(GraphQLSchemaCapability.class);
      case LEGACY -> EnumSet.noneOf(GraphQLSchemaCapability.class);
    };
  }

  private @Nullable EnumSet<GraphQLSchemaCapability> fetchSchemaCapabilitiesFromServer(GraphQLConfigEndpoint endpoint,
                                                                                     @Nullable Runnable retry) {
    String response = GraphQLQueryClient.getInstance(myProject)
      .sendRequest(endpoint, prepareQueryPayload(INTROSPECTION_SCHEMA_CAPABILITIES_QUERY), retry);
    if (response == null) {
      return null;
    }

    EnumSet<GraphQLSchemaCapability> schemaCapabilities;
    try {
      if (LOG.isDebugEnabled()) {
        LOG.debug("Received schema capabilities response: " + response);
      }
      schemaCapabilities = parseSchemaCapabilities(parseResponseJson(response));
    }
    catch (ProcessCanceledException | CancellationException e) {
      throw e;
    }
    catch (Exception e) {
      LOG.warn("Error during parsing schema capabilities response: " + response, e);
      schemaCapabilities = null;
    }

    return schemaCapabilities != null ? schemaCapabilities : EnumSet.allOf(GraphQLSchemaCapability.class);
  }

  private GraphQLSchemaCapabilitiesDetectionStrategy getCapabilitiesDetectionStrategy() {
    return GraphQLSettings.getSettings(myProject).getIntrospectionDetectSchemaCapabilities();
  }

  private CompletableFuture<?> createIntrospectionOutput(String schemaPath,
                                                         GraphQLIntrospectionService.IntrospectionOutput parsedIntrospection,
                                                         GraphQLConfigEndpoint endpoint,
                                                         String rawIntrospectionResponse) {
    try {
      Path filePath = Paths.get(FileUtil.toSystemDependentName(schemaPath));
      Path dirPath = filePath.getParent();
      if (dirPath != null) {
        Files.createDirectories(dirPath);
      }
      VirtualFile dir = dirPath != null ? VirtualFileManager.getInstance().refreshAndFindFileByNioPath(dirPath) : null;
      if (dir == null) {
        throw new IOException("unable to create target directory: path=" + schemaPath);
      }

      return GraphQLIntrospectionSchemaWriter.getInstance(myProject)
        .createOrUpdateIntrospectionFile(parsedIntrospection, dir, filePath.getFileName().toString());
    }
    catch (ProcessCanceledException | CancellationException exception) {
      throw exception;
    }
    catch (Exception e) {
      GraphQLNotificationUtil.handleIntrospectionError(myProject, endpoint, e, null, rawIntrospectionResponse);
      return CompletableFuture.completedFuture(null);
    }
  }

  private String composeIntrospectionQuery(EnumSet<GraphQLSchemaCapability> capabilities) {
    String query = INTROSPECTION_CUSTOM_QUERY;
    if (!query.isBlank()) {
      return query;
    }

    // this is still needed since we can have an issue with parsing values returned from server,
    // especially for custom JSON types, more https://github.com/JetBrains/js-graphql-intellij-plugin/issues/217
    if (GraphQLSettings.getSettings(myProject).isIntrospectionSkipDefaultValues()) {
      capabilities.remove(INPUT_VALUE_DEFAULT_VALUE);
    }

    return buildIntrospectionQueryFromTemplate(capabilities);
  }

  private static EnumSet<GraphQLSchemaCapability> parseSchemaCapabilities(JsonObject introspectionResponse) {
    JsonObject responseObject = introspectionResponse.has("data")
                                ? introspectionResponse.getAsJsonObject("data")
                                : introspectionResponse;

    if (introspectionResponse.has("errors")) {
      JsonElement errors = introspectionResponse.get("errors");
      throw new IllegalArgumentException(
        GraphQLLocalize.graphqlIntrospectionCapabilitiesDetectionFailedErrors(errors != null ? errors.toString() : "[]").get()
      );
    }

    JsonObject typeDefinition = getTypeNonNull(responseObject, "__Type");
    JsonObject fieldDefinition = getTypeNonNull(responseObject, "__Field");
    JsonObject directiveDefinition = getTypeNonNull(responseObject, "__Directive");
    JsonObject inputValueDefinition = getTypeNonNull(responseObject, "__InputValue");

    EnumSet<GraphQLSchemaCapability> capabilities = EnumSet.noneOf(GraphQLSchemaCapability.class);
    if (hasArgument(typeDefinition, "inputFields", "includeDeprecated")) {
      capabilities.add(INCLUDE_DEPRECATED_INPUT_FIELDS);
    }
    if (hasArgument(fieldDefinition, "args", "includeDeprecated")) {
      capabilities.add(INCLUDE_DEPRECATED_FIELD_ARGS);
    }
    if (hasArgument(directiveDefinition, "args", "includeDeprecated")) {
      capabilities.add(INCLUDE_DEPRECATED_DIRECTIVE_ARGS);
    }
    if (hasField(inputValueDefinition, "isDeprecated")) {
      capabilities.add(INPUT_VALUE_IS_DEPRECATED);
    }
    if (hasField(inputValueDefinition, "deprecationReason")) {
      capabilities.add(INPUT_VALUE_DEPRECATION_REASON);
    }
    if (hasField(inputValueDefinition, "defaultValue")) {
      capabilities.add(INPUT_VALUE_DEFAULT_VALUE);
    }
    if (hasField(directiveDefinition, "isRepeatable")) {
      capabilities.add(DIRECTIVE_IS_REPEATABLE);
    }
    if (hasField(typeDefinition, "specifiedByURL")) {
      capabilities.add(SPECIFIED_BY_URL);
    }
    return capabilities;
  }

  private static JsonObject getTypeNonNull(JsonElement receiver, String typeName) {
    JsonObject type = getType(receiver, typeName);
    if (type == null) {
      throw new IllegalArgumentException("Missing " + typeName + " type definition in introspection response");
    }
    return type;
  }

  private static @Nullable JsonObject getType(JsonElement receiver, String typeName) {
    if (!receiver.isJsonObject()) {
      return null;
    }
    JsonObject schema = GraphQLUtil.asSafely(receiver.getAsJsonObject().get("__schema"), JsonObject.class);
    JsonArray typesElement = schema != null ? GraphQLUtil.asSafely(schema.get("types"), JsonArray.class) : null;
    return typesElement != null ? findByName(typesElement, typeName) : null;
  }

  private static @Nullable JsonObject getField(JsonElement receiver, String fieldName) {
    if (!receiver.isJsonObject()) {
      return null;
    }
    JsonArray fieldsElement = GraphQLUtil.asSafely(receiver.getAsJsonObject().get("fields"), JsonArray.class);
    return fieldsElement != null ? findByName(fieldsElement, fieldName) : null;
  }

  private static @Nullable JsonObject getArgument(JsonElement receiver, String fieldName, String argName) {
    JsonObject typeField = getField(receiver, fieldName);
    JsonArray argsElement = typeField != null ? GraphQLUtil.asSafely(typeField.get("args"), JsonArray.class) : null;
    return argsElement != null ? findByName(argsElement, argName) : null;
  }

  private static @Nullable JsonObject findByName(JsonArray elements, String name) {
    for (JsonElement element : elements) {
      if (element.isJsonObject()) {
        JsonElement nameElement = element.getAsJsonObject().get("name");
        if (nameElement != null && name.equals(nameElement.getAsString())) {
          return element.getAsJsonObject();
        }
      }
    }
    return null;
  }

  private static boolean hasField(JsonElement receiver, String fieldName) {
    return getField(receiver, fieldName) != null;
  }

  private static boolean hasArgument(JsonElement receiver, String fieldName, String argName) {
    return getArgument(receiver, fieldName, argName) != null;
  }
}
