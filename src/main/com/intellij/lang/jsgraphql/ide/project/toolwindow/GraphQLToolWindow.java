package com.intellij.lang.jsgraphql.ide.project.toolwindow;

import java.util.Objects;
import consulo.fileEditor.text.TextEditorRequest;
import consulo.document.FileDocumentManager;
import com.intellij.json.JsonFileType;
import com.intellij.lang.jsgraphql.GraphQLConstants;
import com.intellij.lang.jsgraphql.icons.GraphQLIcons;
import com.intellij.lang.jsgraphql.ide.project.schemastatus.GraphQLSchemasPanel;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import com.intellij.lang.jsgraphql.ui.GraphQLUIProjectService;
import consulo.annotation.component.ExtensionImpl;
import consulo.application.Application;
import consulo.application.dumb.DumbAware;
import consulo.codeEditor.Editor;
import consulo.codeEditor.EditorEx;
import consulo.fileEditor.FileEditor;
import consulo.fileEditor.FileEditorManager;
import consulo.fileEditor.TextEditor;
import consulo.fileEditor.text.TextEditorProvider;
import consulo.language.file.light.LightVirtualFile;
import consulo.localize.LocalizeValue;
import consulo.project.Project;
import consulo.project.ui.wm.ToolWindowFactory;
import consulo.project.ui.wm.ToolWindowManager;
import consulo.ui.Component;
import consulo.ui.Label;
import consulo.ui.PseudoComponent;
import consulo.ui.Space;
import consulo.ui.UIAccess;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.ui.cursor.StandardCursors;
import consulo.ui.ex.content.Content;
import consulo.ui.ex.content.ContentManager;
import consulo.ui.ex.toolWindow.ToolWindow;
import consulo.ui.ex.toolWindow.ToolWindowAnchor;
import consulo.ui.image.Image;
import consulo.ui.layout.DockLayout;
import consulo.util.dataholder.Key;
import consulo.virtualFileSystem.VirtualFile;
import consulo.virtualFileSystem.VirtualFileManager;
import org.jspecify.annotations.Nullable;

@ExtensionImpl
public class GraphQLToolWindow implements ToolWindowFactory, DumbAware {
  private static final String GRAPHQL_TOOL_WINDOW = GraphQLConstants.GraphQL;

  public static final String GRAPHQL_TOOL_WINDOW_TOOLBAR = "GraphQLToolWindowToolbar";
  public static final String GRAPHQL_TOOL_WINDOW_POPUP = "GraphQLToolWindowPopup";

  public static final Key<String> FILE_URL_PROPERTY = Key.create("fileUrl");

  private static final Key<TextEditor> QUERY_RESULT_EDITOR_KEY = Key.create("graphql.query.result.editor");

  private static final Key<GraphQLQueryResultHeaderComponent> QUERY_RESULT_HEADER_KEY = Key.create("graphql.query.result.header");

  @Override
  public String getId() {
    return GRAPHQL_TOOL_WINDOW;
  }

  @Override
  public ToolWindowAnchor getAnchor() {
    return ToolWindowAnchor.BOTTOM;
  }

  @Override
  public Image getIcon() {
    return GraphQLIcons.UI.GraphQLToolWindow;
  }

  @Override
  public LocalizeValue getDisplayName() {
    return GraphQLLocalize.graphql();
  }

  @RequiredUIAccess
  @Override
  public void createToolWindowContent(Project project, ToolWindow toolWindow) {
    if (Application.get().isSwingApplication()) {
      createSchemasPanel(project, toolWindow);
    }
    createToolWindowResultEditor(project, toolWindow);
  }

  @RequiredUIAccess
  @SuppressWarnings("deprecation")
  private void createSchemasPanel(Project project, ToolWindow toolWindow) {
    GraphQLSchemasPanel schemasPanel = new GraphQLSchemasPanel(project, toolWindow.getId());
    ContentManager contentManager = toolWindow.getContentManager();
    Content schemasContent = contentManager.getFactory()
      .createContent(schemasPanel, GraphQLLocalize.graphqlTabTitleSchemasProjectStructure().get(), false);
    schemasContent.setCloseable(false);
    schemasContent.setDisposer(schemasPanel);
    contentManager.addContent(schemasContent);
  }

  @RequiredUIAccess
  private void createToolWindowResultEditor(Project project, ToolWindow toolWindow) {
    LightVirtualFile virtualFile = new LightVirtualFile("GraphQL.result.json", JsonFileType.INSTANCE, "");
    FileEditor createdEditor = TextEditorProvider.getInstance()
      .create(new TextEditorRequest(project, virtualFile, Objects.requireNonNull(FileDocumentManager.getInstance().getDocument(virtualFile))));
    if (!(createdEditor instanceof TextEditor fileEditor)) {
      return;
    }
    Editor editor = fileEditor.getEditor();
    EditorEx editorEx = (EditorEx)editor;

    // set read-only mode
    editorEx.setViewer(true);
    editorEx.getSettings().setShowIntentionBulb(false);
    editor.getSettings().setAdditionalLinesCount(0);
    editor.getSettings().setCaretRowShown(false);
    editor.getSettings().setBlinkCaret(false);

    GraphQLQueryResultHeaderComponent header = new GraphQLQueryResultHeaderComponent(project);
    editor.putUserData(QUERY_RESULT_HEADER_KEY, header);
    // finally, set the header as permanent such that it's restored after searches
    editor.setHeaderComponent(header.getComponent());
    GraphQLUIProjectService.setPermanentHeaderComponent(editorEx, header.getComponent());

    ContentManager contentManager = toolWindow.getContentManager();
    Content content = contentManager.getFactory()
      .createUIContent(fileEditor.getUIComponent(), GraphQLLocalize.graphqlTabTitleQueryResult().get(), true);
    content.setCloseable(false);
    content.setShouldDisposeContent(false); // fileEditor will dispose the component itself
    content.setDisposer(fileEditor);
    content.putUserData(QUERY_RESULT_EDITOR_KEY, fileEditor);
    contentManager.addContent(content);
  }

  public static final class GraphQLQueryResultHeaderComponent implements PseudoComponent {
    private final DockLayout component;

    private final Label statusLabel;

    private final Label resultLabel;

    @RequiredUIAccess
    public GraphQLQueryResultHeaderComponent(Project project) {
      statusLabel = Label.create();
      statusLabel.setVisible(false);

      resultLabel = Label.create();
      resultLabel.paddingBuilder().verticalSet(Space.SMALL).horizontalSet(Space.MEDIUM).apply();
      resultLabel.setCursor(StandardCursors.HAND);
      resultLabel.setVisible(false);

      component = DockLayout.create(Space.NONE);
      component.left(statusLabel);
      component.center(resultLabel);

      resultLabel.addClickListener(event -> {
        String fileUrl = resultLabel.getUserData(FILE_URL_PROPERTY);
        if (fileUrl != null) {
          VirtualFile queryFile = VirtualFileManager.getInstance().findFileByUrl(fileUrl);
          if (queryFile != null) {
            FileEditorManager fileEditorManager = FileEditorManager.getInstance(project);
            fileEditorManager.openFileAsync(queryFile, true, true);
          }
        }
      });
    }

    public Label getStatusLabel() {
      return statusLabel;
    }

    public Label getResultLabel() {
      return resultLabel;
    }

    @RequiredUIAccess
    @Override
    public Component getComponent() {
      return component;
    }
  }

  @RequiredUIAccess
  public static @Nullable TextEditor getQueryResultEditor(Project project) {
    UIAccess.assertIsUIThread();
    Content content = getQueryResultContent(project);
    if (content == null) {
      return null;
    }
    return content.getUserData(QUERY_RESULT_EDITOR_KEY);
  }

  private static @Nullable Content getQueryResultContent(Project project) {
    ToolWindow toolWindow = ToolWindowManager.getInstance(project).getToolWindow(GRAPHQL_TOOL_WINDOW);
    if (toolWindow == null) {
      return null;
    }
    return toolWindow.getContentManager().findContent(GraphQLLocalize.graphqlTabTitleQueryResult().get());
  }

  public static @Nullable GraphQLQueryResultHeaderComponent getQueryResultHeader(TextEditor textEditor) {
    return textEditor.getEditor().getUserData(QUERY_RESULT_HEADER_KEY);
  }

  public static void showQueryResultEditor(Project project) {
    project.getUIAccess().giveIfNeed(() -> {
      ToolWindow toolWindow = ToolWindowManager.getInstance(project).getToolWindow(GRAPHQL_TOOL_WINDOW);
      if (toolWindow == null) {
        return;
      }
      Content content = toolWindow.getContentManager().findContent(GraphQLLocalize.graphqlTabTitleQueryResult().get());
      if (content == null) {
        return;
      }
      toolWindow.show(() -> toolWindow.getContentManager().setSelectedContent(content));
      TextEditor textEditor = content.getUserData(QUERY_RESULT_EDITOR_KEY);
      if (textEditor != null) {
        textEditor.getEditor().getScrollingModel().scrollVertically(0);
      }
    });
  }
}
