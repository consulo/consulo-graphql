/*
 *  Copyright (c) 2015-present, Jim Kynde Meyer
 *  All rights reserved.
 *
 *  This source code is licensed under the MIT license found in the
 *  LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ui;

import java.util.Objects;
import consulo.fileEditor.text.TextEditorRequest;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonSerializer;
import com.google.gson.JsonSyntaxException;
import com.intellij.json.JsonFileType;
import com.intellij.lang.jsgraphql.GraphQLConcurrencyUtil;
import com.intellij.lang.jsgraphql.GraphQLFileType;
import com.intellij.lang.jsgraphql.GraphQLParserDefinition;
import com.intellij.lang.jsgraphql.ide.actions.GraphQLExecuteEditorAction;
import com.intellij.lang.jsgraphql.ide.actions.GraphQLOpenConfigAction;
import com.intellij.lang.jsgraphql.ide.actions.GraphQLToggleVariablesAction;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigListener;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigProvider;
import com.intellij.lang.jsgraphql.ide.config.env.GraphQLEditEnvironmentVariablesAction;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLConfigEndpoint;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLConfigSecurity;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLProjectConfig;
import com.intellij.lang.jsgraphql.ide.highlighting.query.GraphQLQueryContext;
import com.intellij.lang.jsgraphql.ide.highlighting.query.GraphQLQueryContextHighlightVisitor;
import com.intellij.lang.jsgraphql.ide.introspection.GraphQLIntrospectionUtil;
import com.intellij.lang.jsgraphql.ide.introspection.GraphQLOpenIntrospectionSchemaAction;
import com.intellij.lang.jsgraphql.ide.introspection.GraphQLQueryClient;
import com.intellij.lang.jsgraphql.ide.introspection.GraphQLRunIntrospectionQueryAction;
import com.intellij.lang.jsgraphql.ide.introspection.remote.GraphQLRemoteSchemasRegistry;
import com.intellij.lang.jsgraphql.ide.introspection.source.GraphQLGeneratedSourcesManager;
import com.intellij.lang.jsgraphql.ide.notifications.GraphQLNotificationUtil;
import com.intellij.lang.jsgraphql.ide.project.schemastatus.GraphQLEndpointsModel;
import com.intellij.lang.jsgraphql.ide.project.toolwindow.GraphQLToolWindow;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import com.intellij.lang.jsgraphql.schema.library.GraphQLLibraryManager;
import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ServiceAPI;
import consulo.annotation.component.ServiceImpl;
import consulo.application.Application;
import consulo.application.ReadAction;
import consulo.application.progress.ProgressBuilderFactory;
import consulo.application.progress.ProgressIndicator;
import consulo.application.ui.wm.IdeFocusManager;
import consulo.codeEditor.Editor;
import consulo.codeEditor.EditorEx;
import consulo.component.messagebus.MessageBusConnection;
import consulo.disposer.Disposable;
import consulo.disposer.Disposer;
import consulo.document.Document;
import consulo.document.FileDocumentManager;
import consulo.fileEditor.EditorNotifications;
import consulo.fileEditor.FileEditor;
import consulo.fileEditor.FileEditorManager;
import consulo.fileEditor.TextEditor;
import consulo.fileEditor.event.FileEditorManagerListener;
import consulo.fileEditor.text.TextEditorProvider;
import consulo.language.codeStyle.CodeStyleManager;
import consulo.language.editor.hint.HintManager;
import consulo.language.file.light.LightVirtualFile;
import consulo.language.psi.PsiFile;
import consulo.language.psi.PsiFileFactory;
import consulo.localize.LocalizeValue;
import consulo.logging.Logger;
import consulo.platform.base.icon.PlatformIconGroup;
import consulo.project.Project;
import consulo.project.ProjectPropertiesComponent;
import consulo.project.ui.notification.NotificationType;
import consulo.ui.ComboBox;
import consulo.ui.Component;
import consulo.ui.Label;
import consulo.ui.Space;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.ui.ex.action.ActionGroup;
import consulo.ui.ex.action.ActionManager;
import consulo.ui.ex.action.ActionPlaces;
import consulo.ui.ex.action.ActionToolbar;
import consulo.ui.ex.action.AnAction;
import consulo.ui.ex.action.DefaultActionGroup;
import consulo.ui.ex.awt.util.Alarm;
import consulo.ui.layout.DockLayout;
import consulo.ui.layout.SplitLayoutPosition;
import consulo.ui.layout.TwoComponentSplitLayout;
import consulo.ui.model.FlatDataModel;
import consulo.ui.model.MutableFlatDataModel;
import consulo.util.collection.ContainerUtil;
import consulo.util.concurrent.coroutine.Coroutine;
import consulo.util.concurrent.coroutine.step.CodeExecution;
import consulo.util.dataholder.Key;
import consulo.util.lang.StringUtil;
import consulo.versionControlSystem.CodeSmellDetector;
import consulo.versionControlSystem.CodeSmellInfo;
import consulo.virtualFileSystem.VirtualFile;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.jspecify.annotations.Nullable;

import javax.swing.event.ListDataEvent;
import javax.swing.event.ListDataListener;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.GeneralSecurityException;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@ServiceAPI(ComponentScope.PROJECT)
@ServiceImpl
@Singleton
public class GraphQLUIProjectService implements Disposable, FileEditorManagerListener, GraphQLConfigListener {

  private static final Logger LOG = Logger.getInstance(GraphQLUIProjectService.class);

  public static final String GRAPH_QL_VARIABLES_JSON = "graphql.variables.json";

  /**
   * Indicates that this virtual file backs a GraphQL variables editor
   */
  public static final Key<Boolean> IS_GRAPH_QL_VARIABLES_VIRTUAL_FILE = Key.create(GRAPH_QL_VARIABLES_JSON);

  /**
   * Gets the variables editor associated with a .graphql query editor
   */
  public static final Key<Editor> GRAPH_QL_VARIABLES_EDITOR = Key.create(GRAPH_QL_VARIABLES_JSON + ".variables.editor");

  /**
   * Gets the query editor associated with a GraphQL variables editor
   */
  public static final Key<Editor> GRAPH_QL_QUERY_EDITOR = Key.create(GRAPH_QL_VARIABLES_JSON + ".query.editor");

  public static final Key<Component> GRAPH_QL_QUERY_COMPONENT = Key.create(GRAPH_QL_VARIABLES_JSON + ".query.component");

  public static final Key<GraphQLEndpointsModel> GRAPH_QL_ENDPOINTS_MODEL = Key.create("graphql.endpoints.model");

  public static final Key<Boolean> GRAPH_QL_EDITOR_QUERYING = Key.create("graphql.editor.querying");

  private static final Key<Boolean> GRAPH_QL_EDITOR_HEADER = Key.create("graphql.editor.header");

  private static final int UPDATE_MS = 500;
  private static final String VARIABLES_PLACEHOLDER = "{ variables }";
  private final Alarm myUpdateUIAlarm = new Alarm(Alarm.ThreadToUse.POOLED_THREAD, this);

  private final Project myProject;

  @Inject
  public GraphQLUIProjectService(Project project) {
    myProject = project;
  }

  public static GraphQLUIProjectService getInstance(Project project) {
    return project.getInstance(GraphQLUIProjectService.class);
  }

  public void projectOpened() {
    MessageBusConnection connection = myProject.getMessageBus().connect(this);

    // listen for editor file tab changes to update the list of current errors
    connection.subscribe(FileEditorManagerListener.class, this);
    // listen for configuration changes
    connection.subscribe(GraphQLConfigListener.class, this);

    myProject.getUIAccess().give(() -> {
      if (myProject.isDisposed()) return;
      // add editor headers to already open files since we've only just added the listener for fileOpened()
      FileEditorManager fileEditorManager = FileEditorManager.getInstance(myProject);
      for (VirtualFile virtualFile : fileEditorManager.getOpenFiles()) {
        insertEditorHeaderComponentIfApplicable(virtualFile);
      }
    });

    // and notify to configure the schema
    myProject.putUserData(GraphQLParserDefinition.GRAPHQL_ACTIVATED, true);
    EditorNotifications.getInstance(myProject).updateAllNotifications();
  }

  // ---- editor tabs listener ----

  @Override
  public void fileOpened(FileEditorManager source, VirtualFile file) {
    if (!isApplicableForToolbar(file)) {
      return;
    }

    myProject.getUIAccess().give(() -> {
      if (myProject.isDisposed()) return;
      insertEditorHeaderComponentIfApplicable(file);
    });
  }

  // ---- configuration listener ----

  @Override
  public void onConfigurationChanged() {
    reloadEndpoints();

    myProject.getUIAccess().give(() -> {
      if (myProject.isDisposed()) return;
      EditorNotifications.getInstance(myProject).updateAllNotifications();
    });
  }

  // ---- implementation ----


  // -- endpoints --

  private void reloadEndpoints() {
    if (Application.get().isHeadlessEnvironment()) return;

    myUpdateUIAlarm.cancelAllRequests();
    myUpdateUIAlarm.addRequest(() -> {
      if (myProject.isDisposed()) return;
      final FileEditorManager fileEditorManager = FileEditorManager.getInstance(myProject);
      final GraphQLConfigProvider configProvider = GraphQLConfigProvider.getInstance(myProject);
      List<VirtualFile> files = ReadAction.compute(
        () -> ContainerUtil.filter(fileEditorManager.getOpenFiles(), f -> GraphQLFileType.isGraphQLFile(f))
      );
      if (myProject.isDisposed()) return;

      for (VirtualFile file : files) {
        List<GraphQLConfigEndpoint> endpoints = ReadAction.compute(() -> {
          GraphQLProjectConfig config = configProvider.resolveProjectConfig(file);
          return config != null ? config.getEndpoints() : Collections.emptyList();
        });

        myProject.getUIAccess().give(() -> {
          if (myProject.isDisposed()) return;
          ReadAction.run(() -> {
            for (FileEditor editor : fileEditorManager.getEditors(file)) {
              if (editor instanceof TextEditor) {
                final GraphQLEndpointsModel endpointsModel =
                  ((TextEditor)editor).getEditor().getUserData(GRAPH_QL_ENDPOINTS_MODEL);
                if (endpointsModel != null) {
                  endpointsModel.reload(endpoints);
                  EditorNotifications.getInstance(myProject).updateNotifications(file);
                }
              }
            }
          });
        });
      }
    }, UPDATE_MS);
  }

  // -- editor header component --

  @RequiredUIAccess
  private void insertEditorHeaderComponentIfApplicable(VirtualFile file) {
    if (!isApplicableForToolbar(file)) {
      return;
    }
    if (ReadAction.compute(() -> shouldSkipEditorHeaderCreation(file))) {
      return;
    }

    FileEditorManager fileEditorManager = FileEditorManager.getInstance(myProject);
    FileEditor fileEditor = fileEditorManager.getSelectedEditor(file);
    if (fileEditor instanceof TextEditor) {
      final Editor editor = ((TextEditor)fileEditor).getEditor();
      if (isGraphQLEditorHeaderComponent(editor.getHeaderComponent())) {
        return;
      }
      final Component headerComponent = createEditorHeaderComponent(fileEditor, editor);
      editor.setHeaderComponent(headerComponent);
      reloadEndpoints();

      if (editor instanceof EditorEx editorEx) {
        setPermanentHeaderComponent(editorEx, headerComponent);
      }
    }
  }

  /**
   * Keeps the header after searches. Frontends without permanent editor headers keep the plain header.
   */
  @RequiredUIAccess
  public static void setPermanentHeaderComponent(EditorEx editor, Component headerComponent) {
    try {
      editor.setPermanentHeaderComponent(headerComponent);
    }
    catch (UnsupportedOperationException e) {
      LOG.debug(e);
    }
  }

  private static boolean isApplicableForToolbar(VirtualFile file) {
    return GraphQLFileType.isGraphQLFile(file);
  }

  private boolean shouldSkipEditorHeaderCreation(VirtualFile file) {
    return GraphQLLibraryManager.getInstance(myProject).isLibraryRoot(file) ||
           GraphQLGeneratedSourcesManager.getInstance(myProject).isGeneratedFile(file) ||
           GraphQLRemoteSchemasRegistry.getInstance(myProject).isRemoteSchemaFile(file);
  }

  private static boolean isGraphQLEditorHeaderComponent(@Nullable Component component) {
    return component != null && Boolean.TRUE.equals(component.getUserData(GRAPH_QL_EDITOR_HEADER));
  }

  @RequiredUIAccess
  private Component createEditorHeaderComponent(FileEditor fileEditor, Editor editor) {
    final DockLayout headerComponent = DockLayout.create(Space.NONE);
    headerComponent.putUserData(GRAPH_QL_EDITOR_HEADER, Boolean.TRUE);

    // variables & settings actions
    final DefaultActionGroup settingsActions = new DefaultActionGroup();
    settingsActions.add(new GraphQLOpenConfigAction());
    final AnAction editEnvironmentVariablesAction = ActionManager.getInstance().getAction(GraphQLEditEnvironmentVariablesAction.ACTION_ID);
    if (editEnvironmentVariablesAction != null) {
      settingsActions.add(editEnvironmentVariablesAction);
    }
    settingsActions.addSeparator();
    settingsActions.add(new GraphQLToggleVariablesAction());

    final Component settingsToolbar = createToolbar(settingsActions, headerComponent);
    headerComponent.left(settingsToolbar);

    // query execute
    final DefaultActionGroup queryActions = new DefaultActionGroup();
    final AnAction executeGraphQLAction = ActionManager.getInstance().getAction(GraphQLExecuteEditorAction.ACTION_ID);
    if (executeGraphQLAction != null) {
      queryActions.add(executeGraphQLAction);
    }
    queryActions.addSeparator();
    queryActions.add(new GraphQLRunIntrospectionQueryAction());
    queryActions.add(new GraphQLOpenIntrospectionSchemaAction());
    final Component queryToolbar = createToolbar(queryActions, headerComponent);

    // configured endpoints combo box

    final GraphQLEndpointsModel endpointsModel =
      new GraphQLEndpointsModel(Collections.emptyList(), ProjectPropertiesComponent.getInstance(myProject));
    final ComboBox<GraphQLConfigEndpoint> endpointComboBox = createEndpointComboBox(endpointsModel);
    endpointComboBox.setToolTipText(GraphQLLocalize.graphqlEndpointTooltip());
    editor.putUserData(GRAPH_QL_ENDPOINTS_MODEL, endpointsModel);
    final DockLayout endpointComboBoxPanel = DockLayout.create(Space.NONE);
    endpointComboBoxPanel.paddingBuilder().topSet(Space.X_SMALL).bottomSet(Space.X_SMALL).horizontalSet(Space.X_SMALL).apply();
    endpointComboBoxPanel.center(endpointComboBox);

    // splitter to resize endpoints
    final TwoComponentSplitLayout splitter = TwoComponentSplitLayout.create(SplitLayoutPosition.HORIZONTAL).withProportion(25);
    splitter.setFirstComponent(endpointComboBoxPanel);
    splitter.setSecondComponent(queryToolbar);

    headerComponent.center(splitter);

    // variables editor
    final LightVirtualFile virtualFile = new LightVirtualFile(GRAPH_QL_VARIABLES_JSON, JsonFileType.INSTANCE, "");
    final FileEditor variablesFileEditor = TextEditorProvider.getInstance()
      .create(new TextEditorRequest(myProject, virtualFile, Objects.requireNonNull(FileDocumentManager.getInstance().getDocument(virtualFile))));
    Disposer.register(fileEditor, variablesFileEditor);

    final EditorEx variablesEditor = (EditorEx)((TextEditor)variablesFileEditor).getEditor();
    virtualFile.putUserData(IS_GRAPH_QL_VARIABLES_VIRTUAL_FILE, Boolean.TRUE);
    variablesEditor.setPlaceholder(VARIABLES_PLACEHOLDER);
    variablesEditor.setShowPlaceholderWhenFocused(true);
    variablesEditor.getSettings().setRightMarginShown(false);
    variablesEditor.getSettings().setAdditionalLinesCount(0);
    variablesEditor.getSettings().setShowIntentionBulb(false);
    variablesEditor.getSettings().setFoldingOutlineShown(false);
    variablesEditor.getSettings().setLineNumbersShown(false);
    variablesEditor.getSettings().setLineMarkerAreaShown(false);
    variablesEditor.getSettings().setCaretRowShown(false);
    variablesEditor.putUserData(GRAPH_QL_ENDPOINTS_MODEL, endpointsModel);

    // link the query and variables editor together
    variablesEditor.putUserData(GRAPH_QL_QUERY_EDITOR, editor);
    editor.putUserData(GRAPH_QL_VARIABLES_EDITOR, variablesEditor);

    final DockLayout variablesPanel = DockLayout.create(Space.NONE);
    variablesPanel.center(variablesFileEditor.getUIComponent());
    variablesPanel.setHeight(150);
    variablesPanel.borderBuilder().topSet().apply();
    // hide variables by default
    variablesPanel.setVisible(false);
    variablesEditor.putUserData(GRAPH_QL_QUERY_COMPONENT, variablesPanel);

    headerComponent.bottom(variablesPanel);

    return headerComponent;
  }

  @RequiredUIAccess
  private static ComboBox<GraphQLConfigEndpoint> createEndpointComboBox(GraphQLEndpointsModel endpointsModel) {
    final MutableFlatDataModel<GraphQLConfigEndpoint> endpointsDataModel = FlatDataModel.of(endpointsModel.getItems());
    final ComboBox<GraphQLConfigEndpoint> endpointComboBox = ComboBox.create(endpointsDataModel);
    endpointComboBox.setTextRenderer(endpoint -> endpoint != null ? LocalizeValue.of(endpoint.toString()) : LocalizeValue.empty());
    endpointComboBox.setValue(endpointsModel.getSelected(), false);
    endpointComboBox.addValueListener(event -> endpointsModel.setSelectedItem(event.getValue()));
    endpointsModel.addListDataListener(new ListDataListener() {
      @Override
      public void intervalAdded(ListDataEvent e) {
        syncEndpointComboBox(endpointsModel, endpointsDataModel, endpointComboBox);
      }

      @Override
      public void intervalRemoved(ListDataEvent e) {
        syncEndpointComboBox(endpointsModel, endpointsDataModel, endpointComboBox);
      }

      @Override
      public void contentsChanged(ListDataEvent e) {
        syncEndpointComboBox(endpointsModel, endpointsDataModel, endpointComboBox);
      }
    });
    return endpointComboBox;
  }

  @RequiredUIAccess
  private static void syncEndpointComboBox(GraphQLEndpointsModel endpointsModel,
                                           MutableFlatDataModel<GraphQLConfigEndpoint> endpointsDataModel,
                                           ComboBox<GraphQLConfigEndpoint> endpointComboBox) {
    List<GraphQLConfigEndpoint> items = endpointsModel.getItems();
    boolean sameItems = endpointsDataModel.getSize() == items.size();
    for (int i = 0; sameItems && i < items.size(); i++) {
      sameItems = endpointsDataModel.get(i).equals(items.get(i));
    }
    if (!sameItems) {
      endpointsDataModel.replaceAll(items);
    }
    endpointComboBox.setValue(endpointsModel.getSelected(), false);
  }

  @RequiredUIAccess
  private static Component createToolbar(ActionGroup actionGroup, Component parent) {
    final ActionToolbar toolbar = ActionManager.getInstance().createActionToolbar(ActionPlaces.EDITOR_TOOLBAR, actionGroup, true);
    toolbar.setTargetUIComponent(parent);
    return toolbar.getUIComponent();
  }

  @RequiredUIAccess
  public void executeGraphQL(Editor editor, VirtualFile virtualFile) {
    final GraphQLEndpointsModel endpointsModel = editor.getUserData(GRAPH_QL_ENDPOINTS_MODEL);
    if (endpointsModel == null) {
      return;
    }
    final GraphQLConfigEndpoint selectedEndpoint =
      GraphQLIntrospectionUtil.promptForEnvVariables(myProject, endpointsModel.getSelected());
    if (selectedEndpoint == null || selectedEndpoint.getUrl() == null) {
      return;
    }

    final GraphQLQueryContext context = GraphQLQueryContextHighlightVisitor.getQueryContextBufferAndHighlightUnused(editor);

    Map<String, Object> requestData = new HashMap<>();
    requestData.put("query", context.query);
    try {
      requestData.put("variables", getQueryVariables(editor));
    }
    catch (JsonSyntaxException jse) {
      Editor errorEditor = editor.getUserData(GRAPH_QL_VARIABLES_EDITOR);
      String errorMessage = jse.getMessage();
      if (errorEditor != null) {
        IdeFocusManager.getGlobalInstance().requestFocus(errorEditor.getContentUIComponent(), true);
        final VirtualFile errorFile = FileDocumentManager.getInstance().getFile(errorEditor.getDocument());
        if (errorFile != null) {
          final List<CodeSmellInfo> errors = CodeSmellDetector.getInstance(myProject).findCodeSmells(
            Collections.singletonList(errorFile));
          for (CodeSmellInfo error : errors) {
            errorMessage = error.getDescription();
            errorEditor.getCaretModel().moveToOffset(error.getTextRange().getStartOffset());
            break;
          }
        }
      }
      else {
        errorEditor = editor;
      }
      HintManager.getInstance().showErrorHint(
        errorEditor,
        GraphQLLocalize.graphqlHintTextFailedToParseVariablesAsJson(String.valueOf(errorMessage)),
        HintManager.UNDER
      );
      return;
    }
    String payload = createQueryJsonSerializer().toJson(requestData);
    HttpRequest request = GraphQLQueryClient.getInstance(myProject).createRequest(selectedEndpoint, payload);
    if (request == null) {
      return;
    }
    final String url = selectedEndpoint.getUrl();
    //noinspection DialogTitleCapitalization
    myProject.getApplication().getInstance(ProgressBuilderFactory.class)
      .newProgressBuilder(myProject, GraphQLLocalize.graphqlProgressTitleExecutingGraphql())
      .execute(myProject.getUIAccess(), () -> Coroutine.first(CodeExecution.run(continuation -> {
        ProgressIndicator.from(continuation).setIndeterminate(true);
        runQuery(editor, virtualFile, context, url, request, selectedEndpoint);
      })))
      .whenComplete((result, error) -> {
        if (error != null && !GraphQLConcurrencyUtil.isCancellation(error)) {
          LOG.error("GraphQL query execution failed", error);
        }
      });
  }

  private void runQuery(Editor editor,
                        VirtualFile virtualFile,
                        GraphQLQueryContext context,
                        String url,
                        HttpRequest request,
                        GraphQLConfigEndpoint endpoint) {
    try {
      GraphQLConfigSecurity sslConfig = GraphQLConfigSecurity.getSecurityConfig(endpoint.getConfig());
      try (final HttpClient httpClient = GraphQLQueryClient.getInstance(myProject).createHttpClient(url, sslConfig)) {
        editor.putUserData(GRAPH_QL_EDITOR_QUERYING, true);

        String responseBody;
        String contentType;
        long start = System.currentTimeMillis();
        long end;
        try {
          final HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
          responseBody = StringUtil.notNullize(response.body());
          contentType = response.headers().firstValue("Content-Type").orElse(null);
        }
        finally {
          end = System.currentTimeMillis();
        }

        final String responseJson = responseBody;
        final long executionTime = end - start;
        final boolean reformatJson = contentType != null && contentType.startsWith("application/json");
        final Integer errorCount = getErrorCount(responseJson);
        myProject.getUIAccess().give(() -> {
          if (myProject.isDisposed()) return;
          TextEditor queryResultEditor = GraphQLToolWindow.getQueryResultEditor(myProject);
          if (queryResultEditor == null) {
            return;
          }

          updateQueryResultEditor(responseJson, queryResultEditor, reformatJson);
          LocalizeValue queryResultText = GraphQLLocalize.graphqlQueryResultStatistics(
            virtualFile.getName(),
            executionTime,
            bytesToDisplayString(responseJson.length())
          );

          if (errorCount != null && errorCount > 0) {
            queryResultText = LocalizeValue.join(queryResultText, GraphQLLocalize.graphqlQueryResultStatisticsError(
              errorCount,
              errorCount > 1
              ? GraphQLLocalize.graphqlQueryResultStatisticsMultipleErrors().get()
              : GraphQLLocalize.graphqlQueryResultStatisticsSingleError().get()
            ));

            if (context.onError != null) {
              context.onError.run();
            }
          }

          GraphQLToolWindow.GraphQLQueryResultHeaderComponent queryResultHeader =
            GraphQLToolWindow.getQueryResultHeader(queryResultEditor);
          if (queryResultHeader == null) return;

          Label queryResultLabel = queryResultHeader.getResultLabel();
          queryResultLabel.setText(queryResultText);
          queryResultLabel.putUserData(GraphQLToolWindow.FILE_URL_PROPERTY, virtualFile.getUrl());
          if (!queryResultLabel.isVisible()) {
            queryResultLabel.setVisible(true);
          }

          Label queryStatusLabel = queryResultHeader.getStatusLabel();
          queryStatusLabel.setVisible(errorCount != null);
          if (queryStatusLabel.isVisible() && errorCount != null) {
            if (errorCount == 0) {
              queryStatusLabel.paddingBuilder().topSet(Space.X_SMALL).leftSet(Space.MEDIUM).rightReset().bottomReset().apply();
              queryStatusLabel.setImage(PlatformIconGroup.generalInspectionsok());
            }
            else {
              queryStatusLabel.paddingBuilder().topSet(Space.X_SMALL).leftSet(Space.LARGE).rightSet(Space.SMALL).bottomReset().apply();
              queryStatusLabel.setImage(PlatformIconGroup.ideErrorpoint());
            }
          }

          GraphQLToolWindow.showQueryResultEditor(myProject);
        });
      }
      finally {
        editor.putUserData(GRAPH_QL_EDITOR_QUERYING, null);
      }
    }
    catch (IOException | GeneralSecurityException e) {
      GraphQLNotificationUtil.handleGenericRequestError(myProject, url, e, NotificationType.WARNING);
    }
    catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  public void showQueryResult(String jsonResponse) {
    myProject.getUIAccess().give(() -> {
      if (myProject.isDisposed()) return;
      TextEditor textEditor = GraphQLToolWindow.getQueryResultEditor(myProject);
      if (textEditor == null) return;

      updateQueryResultEditor(jsonResponse, textEditor, true);
      GraphQLToolWindow.showQueryResultEditor(myProject);
    });
  }

  @RequiredUIAccess
  private void updateQueryResultEditor(final String responseJson, TextEditor textEditor, boolean reformatJson) {
    Application.get().runWriteAction(() -> {
      String documentJson = StringUtil.convertLineSeparators(responseJson);
      if (reformatJson) {
        final PsiFileFactory psiFileFactory = PsiFileFactory.getInstance(myProject);
        final PsiFile jsonPsiFile = psiFileFactory.createFileFromText("", JsonFileType.INSTANCE, documentJson);
        CodeStyleManager.getInstance(myProject).reformat(jsonPsiFile);
        final Document document = jsonPsiFile.getViewProvider().getDocument();
        if (document != null) {
          documentJson = document.getText();
        }
      }

      final Document document = textEditor.getEditor().getDocument();
      document.setText(documentJson);
    });
  }

  private static Gson createQueryJsonSerializer() {
    return new GsonBuilder()
      .registerTypeAdapter(Double.class, (JsonSerializer<Double>)(number, type, jsonSerializationContext) -> {
        if (!Double.isFinite(number)) {
          throw new IllegalArgumentException(String.format("'%s' is not a valid number", number));
        }

        // convert `12.0` to `12` to conform Int types
        if (number == Math.rint(number)) {
          return new JsonPrimitive(number.intValue());
        }

        return new JsonPrimitive(number);
      })
      // explicit nulls could be a part of a service api
      .serializeNulls()
      .create();
  }

  private static @Nullable Integer getErrorCount(String responseJson) {
    try {
      final Map<?, ?> res = new Gson().fromJson(responseJson, Map.class);
      if (res != null) {
        final Object errors = res.get("errors");
        if (errors instanceof Collection) {
          return ((Collection<?>)errors).size();
        }
        return 0;
      }
    }
    catch (JsonSyntaxException ignored) {
    }
    return null;
  }

  private static @Nullable Object getQueryVariables(Editor editor) {
    final Editor variablesEditor = editor.getUserData(GRAPH_QL_VARIABLES_EDITOR);
    if (variablesEditor != null) {
      final String variables = variablesEditor.getDocument().getText();
      if (!variables.isBlank()) {
        return new Gson().fromJson(variables, Map.class);
      }
    }
    return null;
  }

  private static String bytesToDisplayString(long bytes) {
    if (bytes < 1000) return GraphQLLocalize.graphqlQueryResultWindowBytesCount(bytes).get();
    int exp = (int)(Math.log(bytes) / Math.log(1000));
    String pre = ("kMGTPE").charAt(exp - 1) + "";
    return String.format("%.1f %sb", bytes / Math.pow(1000, exp), pre);
  }

  public static void setHeadersFromOptions(GraphQLConfigEndpoint endpoint, HttpRequest.Builder request) {
    final Map<String, @Nullable Object> headers = endpoint.getHeaders();
    for (Map.Entry<String, @Nullable Object> entry : headers.entrySet()) {
      Object value = entry.getValue();
      if (value == null) continue;

      request.setHeader(entry.getKey(), String.valueOf(value));
    }
  }

  @Override
  public void dispose() {
    removeHeaderComponents();
  }

  private void removeHeaderComponents() {
    for (FileEditor fileEditor : FileEditorManager.getInstance(myProject).getAllEditors()) {
      if (!(fileEditor instanceof TextEditor)) {
        continue;
      }

      Editor editor = ((TextEditor)fileEditor).getEditor();
      if (!isGraphQLEditorHeaderComponent(editor.getHeaderComponent())) {
        continue;
      }

      if (editor instanceof EditorEx) {
        ((EditorEx)editor).setPermanentHeaderComponent(null);
      }
      editor.setHeaderComponent(null);
      editor.putUserData(GRAPH_QL_ENDPOINTS_MODEL, null);
      editor.putUserData(GRAPH_QL_VARIABLES_EDITOR, null);
    }
  }
}
