/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 *
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.introspection;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.intellij.lang.jsgraphql.GraphQLSettings;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigListener;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigProvider;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLConfig;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLConfigEndpoint;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLProjectConfig;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLSchemaPointer;
import com.intellij.lang.jsgraphql.ide.notifications.GraphQLNotificationUtil;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import com.intellij.lang.jsgraphql.schema.GraphQLKnownTypes;
import com.intellij.lang.jsgraphql.schema.GraphQLRegistryInfo;
import com.intellij.lang.jsgraphql.schema.GraphQLSchemaInfo;
import com.intellij.lang.jsgraphql.types.GraphQLError;
import com.intellij.lang.jsgraphql.types.language.Document;
import com.intellij.lang.jsgraphql.types.schema.idl.SchemaParser;
import com.intellij.lang.jsgraphql.types.schema.idl.SchemaPrinter;
import com.intellij.lang.jsgraphql.types.schema.idl.UnExecutableSchemaGenerator;
import com.intellij.lang.jsgraphql.types.schema.idl.errors.SchemaProblem;
import com.intellij.lang.jsgraphql.ui.GraphQLUIProjectService;
import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ServiceAPI;
import consulo.annotation.component.ServiceImpl;
import consulo.application.ApplicationManager;
import consulo.application.ReadAction;
import consulo.component.ProcessCanceledException;
import consulo.component.PropertiesComponent;
import consulo.component.messagebus.MessageBusConnection;
import consulo.disposer.Disposable;
import consulo.fileEditor.FileEditorManager;
import consulo.logging.Logger;
import consulo.project.DumbService;
import consulo.project.Project;
import consulo.project.ProjectPropertiesComponent;
import consulo.project.ui.notification.Notification;
import consulo.project.ui.notification.NotificationAction;
import consulo.project.ui.notification.NotificationService;
import consulo.ui.ModalityState;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.ui.ex.action.AnActionEvent;
import consulo.util.collection.ContainerUtil;
import consulo.util.lang.StringUtil;
import consulo.util.lang.ref.Ref;
import consulo.virtualFileSystem.StandardFileSystems;
import consulo.virtualFileSystem.VirtualFile;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import static com.intellij.lang.jsgraphql.ide.notifications.GraphQLNotificationUtil.handleIntrospectionError;
import static com.intellij.lang.jsgraphql.ide.notifications.GraphQLNotificationUtil.showInvalidConfigurationNotification;

@ServiceAPI(ComponentScope.PROJECT)
@ServiceImpl
@Singleton
public final class GraphQLIntrospectionService implements Disposable {
  private static final Logger LOG = Logger.getInstance(GraphQLIntrospectionService.class);

  public static final String GRAPHQL_TRUST_ALL_HOSTS = "graphql.trust.all.hosts";

  private volatile GraphQLIntrospectionTask latestIntrospection = null;
  private final AtomicBoolean myIntrospected = new AtomicBoolean();
  private final Project myProject;
  private final NotificationService myNotificationService;

  public static GraphQLIntrospectionService getInstance(Project project) {
    return project.getInstance(GraphQLIntrospectionService.class);
  }

  @Inject
  public GraphQLIntrospectionService(Project project, NotificationService notificationService) {
    myProject = project;
    myNotificationService = notificationService;

    MessageBusConnection connection = project.getMessageBus().connect(this);
    connection.subscribe(GraphQLConfigListener.class, () -> {
      latestIntrospection = null;

      if (myIntrospected.compareAndSet(false, true)) {
        introspectEndpoints();
      }
    });
  }

  public @Nullable GraphQLIntrospectionTask getLatestIntrospection() {
    return latestIntrospection;
  }

  @RequiredUIAccess
  public void performIntrospectionQuery(GraphQLConfigEndpoint selectedEndpoint) {
    // store the endpoint before substituting environment variables
    GraphQLIntrospectionTask introspectionTask = new GraphQLIntrospectionTask(myProject, selectedEndpoint);
    latestIntrospection = introspectionTask;

    GraphQLConfigEndpoint preparedEndpoint = GraphQLIntrospectionUtil.promptForEnvVariables(myProject, selectedEndpoint);
    if (preparedEndpoint == null || !isEndpointConfigurationValid(preparedEndpoint)) return;

    GraphQLIntrospectionQueryExecutor.getInstance(myProject).runIntrospectionQuery(preparedEndpoint, introspectionTask);
  }

  private boolean isEndpointConfigurationValid(GraphQLConfigEndpoint endpoint) {
    GraphQLProjectConfig projectConfig = endpoint.getConfig();
    VirtualFile configFile = projectConfig != null ? projectConfig.getFile() : null;
    if (projectConfig == null || configFile == null) {
      showInvalidConfigurationNotification(
        GraphQLLocalize.graphqlNotificationIntrospectionEndpointConfigNotFound(),
        endpoint.getFile(),
        myProject
      );
      return false;
    }

    if (StringUtil.isEmptyOrSpaces(endpoint.getUrl())) {
      showInvalidConfigurationNotification(
        GraphQLLocalize.graphqlNotificationIntrospectionEmptyEndpointUrl(),
        endpoint.getFile(),
        myProject
      );
      return false;
    }

    GraphQLSchemaPointer pointer = endpoint.getSchemaPointer();
    String schemaPath = pointer != null ? pointer.getOutputPath() : null;

    if (StringUtil.isEmptyOrSpaces(schemaPath)) {
      if (pointer == null || !pointer.isRemote()) {
        showInvalidConfigurationNotification(
          GraphQLLocalize.graphqlNotificationIntrospectionEmptySchemaPath(
            pointer != null ? GraphQLLocalize.graphqlNotificationIntrospectionEmptySchemaPathProvided(
              pointer.getPattern()
            ).get() : ""
          ),
          endpoint.getFile(),
          myProject
        );
      }
      else {
        showInvalidConfigurationNotification(
          GraphQLLocalize.graphqlNotificationIntrospectionUnableToBuildPath(),
          endpoint.getFile(),
          myProject
        );
      }
      return false;
    }

    return true;
  }

  public @Nullable NotificationAction createTrustAllHostsAction() {
    PropertiesComponent propertiesComponent = ProjectPropertiesComponent.getInstance(myProject);
    if (propertiesComponent.isTrueValue(GRAPHQL_TRUST_ALL_HOSTS)) return null;

    return NotificationAction.createExpiring(
      GraphQLLocalize.graphqlNotificationTrustAllHosts(),
      (e, notification) -> propertiesComponent.setValue(GRAPHQL_TRUST_ALL_HOSTS, true));
  }

  public static String printIntrospectionAsGraphQL(Project project, String introspectionJson) {
    return printIntrospectionAsGraphQL(project, GraphQLQueryClient.parseResponseJsonAsMap(introspectionJson));
  }

  public static String printIntrospectionAsGraphQL(Project project, Map<String, Object> introspection) {
    introspection = getIntrospectionSchemaDataFromParsedResponse(introspection);

    GraphQLSettings settings = GraphQLSettings.getSettings(project);
    if (settings.isIntrospectionSkipDefaultValues()) {
      // strip out the defaultValues that are potentially non-spec compliant
      Ref<Consumer<Object>> defaultValueVisitJson = Ref.create();
      defaultValueVisitJson.set((value) -> {
        if (value instanceof Collection) {
          ((Collection<?>)value).forEach(colValue -> defaultValueVisitJson.get().accept(colValue));
        }
        else if (value instanceof Map) {
          ((Map<?, ?>)value).remove("defaultValue");
          ((Map<?, ?>)value).values().forEach(mapValue -> defaultValueVisitJson.get().accept(mapValue));
        }
      });
      defaultValueVisitJson.get().accept(introspection);
    }

    Document schemaDefinition = new GraphQLIntrospectionResultToSchema(project).createSchemaDefinition(introspection);
    SchemaPrinter.Options options = SchemaPrinter.Options
      .defaultOptions()
      .includeScalarTypes(true)
      .includeSchemaDefinition(true)
      .includeEmptyTypes(settings.isIntrospectionIncludeEmptyTypes())
      .includeDirectives(directive -> !GraphQLKnownTypes.DEFAULT_DIRECTIVES.contains(directive.getName()));

    GraphQLRegistryInfo registryInfo = new GraphQLRegistryInfo(new SchemaParser().buildRegistry(schemaDefinition), false);
    GraphQLSchemaInfo schemaInfo = new GraphQLSchemaInfo(
      UnExecutableSchemaGenerator.makeUnExecutableSchema(registryInfo.getTypeDefinitionRegistry()),
      Collections.emptyList(),
      registryInfo
    );

    List<GraphQLError> errors = schemaInfo.getErrors(project);
    if (!errors.isEmpty()) {
      for (GraphQLError error : errors) {
        LOG.warn(error.getMessage());
      }
    }

    try {
      return new SchemaPrinter(project, options).print(schemaInfo.getSchema());
    }
    catch (ProcessCanceledException e) {
      throw e;
    }
    catch (Exception e) {
      if (!errors.isEmpty()) {
        throw new SchemaProblem(errors);
      }
      else {
        throw e;
      }
    }
  }

  enum IntrospectionOutputFormat {
    JSON,
    SDL
  }

  record IntrospectionOutput(String schemaText, IntrospectionOutputFormat format) {
  }

  private static @Nullable Map<String, Object> parseIntrospectionResponse(Project project,
                                                                          GraphQLConfigEndpoint endpoint,
                                                                          String introspectionResponse) {
    try {
      Map<String, Object> introspection = GraphQLQueryClient.parseResponseJsonAsMap(introspectionResponse);
      if (GraphQLIntrospectionUtil.getErrorCountFromResponse(introspection) > 0) {
        GraphQLUIProjectService.getInstance(project).showQueryResult(introspectionResponse);
      }
      return introspection;
    }
    catch (JsonParseException exception) {
      handleIntrospectionError(project, endpoint, exception,
                               GraphQLLocalize.graphqlNotificationIntrospectionParseError().get(),
                               introspectionResponse);
      return null;
    }
  }

  static @Nullable IntrospectionOutput parseIntrospectionOutput(Project project,
                                                                GraphQLConfigEndpoint endpoint,
                                                                String schemaPath,
                                                                String rawIntrospectionResponse) {
    Map<String, Object> parsedIntrospection = parseIntrospectionResponse(project, endpoint, rawIntrospectionResponse);
    if (parsedIntrospection == null) return null;

    IntrospectionOutputFormat format = schemaPath.endsWith(".json") ? IntrospectionOutputFormat.JSON : IntrospectionOutputFormat.SDL;
    try {
      // always try to print the schema to validate it since that will be done in schema discovery of the JSON anyway
      String schemaAsSDL = printIntrospectionAsGraphQL(project, parsedIntrospection);
      String schemaText = format == IntrospectionOutputFormat.SDL ? schemaAsSDL : rawIntrospectionResponse;
      return new IntrospectionOutput(schemaText, format);
    }
    catch (ProcessCanceledException | CancellationException exception) {
      throw exception;
    }
    catch (Exception exception) {
      handleIntrospectionError(project, endpoint, exception, null, rawIntrospectionResponse);
      return null;
    }
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> getIntrospectionSchemaDataFromParsedResponse(Map<String, Object> introspection) {
    if (introspection.containsKey("__schema")) {
      return introspection;
    }

    // possibly a full query result
    if (introspection.containsKey("errors")) {
      Object errorsValue = introspection.get("errors");
      if (errorsValue instanceof Collection<?> && !((Collection<?>)errorsValue).isEmpty()) {
        throw new IllegalArgumentException(
          GraphQLLocalize.graphqlIntrospectionErrors(new Gson().toJson(errorsValue)).get());
      }
    }
    if (!introspection.containsKey("data")) {
      throw new IllegalArgumentException(GraphQLLocalize.graphqlIntrospectionMissingData().get());
    }
    introspection = (Map<String, Object>)introspection.get("data");
    if (!introspection.containsKey("__schema")) {
      throw new IllegalArgumentException(GraphQLLocalize.graphqlIntrospectionMissingSchema().get());
    }
    return introspection;
  }

  private void introspectEndpoints() {
    DumbService.getInstance(myProject).smartInvokeLater(() -> {
      ApplicationManager.getApplication().executeOnPooledThread(() -> {
        if (myProject.isDisposed()) {
          return;
        }

        Set<String> visitedUrls = new HashSet<>();

        List<GraphQLProjectConfig> configList = GraphQLConfigProvider.getInstance(myProject).getAllConfigs().stream()
          .map(GraphQLConfig::getDefault)
          .filter(Objects::nonNull)
          .toList();

        for (GraphQLProjectConfig config : configList) {
          GraphQLSchemaPointer schemaPointer = ContainerUtil.getFirstItem(config.getSchema());
          if (schemaPointer == null) {
            continue;
          }

          String schemaPath = schemaPointer.getFilePath();
          if (schemaPath == null) {
            continue;
          }

          List<GraphQLConfigEndpoint> endpoints = config.getEndpoints();
          for (GraphQLConfigEndpoint endpoint : endpoints) {
            if (!Boolean.TRUE.equals(endpoint.getIntrospect()) || schemaPath.isBlank()) {
              continue;
            }
            String url = endpoint.getUrl();
            if (!visitedUrls.add(url)) {
              continue;
            }

            Notification introspect = myNotificationService
              .newInfo(GraphQLNotificationUtil.NOTIFICATION_GROUP)
              .title(GraphQLLocalize.graphqlNotificationLoadSchemaFromEndpointTitle())
              .content(GraphQLLocalize.graphqlNotificationLoadSchemaFromEndpointBody(endpoint.getDisplayName()))
              .important()
              .create();


            introspect.addAction(new NotificationAction(
              GraphQLLocalize.graphqlNotificationLoadSchemaFromEndpointAction(url)) {
              @RequiredUIAccess
              @Override
              public void actionPerformed(AnActionEvent e, Notification notification) {
                performIntrospectionQuery(endpoint);
              }
            });

            VirtualFile schemaFile = ReadAction.compute(() -> StandardFileSystems.local().findFileByPath(schemaPath));
            if (schemaFile != null) {
              introspect.addAction(new NotificationAction(GraphQLLocalize.graphqlNotificationContentOpenSchemaFile()) {
                @RequiredUIAccess
                @Override
                public void actionPerformed(AnActionEvent e, Notification notification) {
                  if (schemaFile.isValid()) {
                    FileEditorManager.getInstance(myProject).openFileAsync(schemaFile, true);
                  }
                  else {
                    notification.expire();
                  }
                }
              });
            }
            introspect.notify(null);
          }
        }
      });
    }, ModalityState.nonModal());
  }

  @Override
  public void dispose() {
  }
}
