/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.project.schemastatus;

import com.intellij.lang.jsgraphql.ide.actions.GraphQLRestartSchemaDiscoveryAction;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigFactory;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigListener;
import com.intellij.lang.jsgraphql.ide.project.toolwindow.GraphQLToolWindow;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import com.intellij.lang.jsgraphql.schema.GraphQLSchemaCacheChangeListener;
import com.intellij.lang.jsgraphql.schema.GraphQLSchemaContentChangeListener;
import com.intellij.lang.jsgraphql.schema.GraphQLSchemaContentTracker;
import consulo.application.Application;
import consulo.application.dumb.IndexNotReadyException;
import consulo.component.ProcessCanceledException;
import consulo.component.messagebus.MessageBusConnection;
import consulo.disposer.Disposable;
import consulo.fileEditor.FileEditorManager;
import consulo.language.editor.inspection.scheme.InspectionProfile;
import consulo.language.editor.inspection.scheme.event.ProfileChangeAdapter;
import consulo.platform.base.icon.PlatformIconGroup;
import consulo.project.Project;
import consulo.project.event.DumbModeListener;
import consulo.project.ui.wm.ToolWindowManager;
import consulo.project.ui.wm.ToolWindowManagerListener;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.ui.ex.action.ActionManager;
import consulo.ui.ex.action.ActionToolbar;
import consulo.ui.ex.action.AnAction;
import consulo.ui.ex.action.AnActionEvent;
import consulo.ui.ex.action.AnActionWithSyncUpdate;
import consulo.ui.ex.action.CommonActionsManager;
import consulo.ui.ex.action.DefaultActionGroup;
import consulo.ui.ex.awt.IdeBorderFactory;
import consulo.ui.ex.awt.JBScrollPane;
import consulo.ui.ex.awt.PopupHandler;
import consulo.ui.ex.awt.SideBorder;
import consulo.ui.ex.awt.speedSearch.TreeSpeedSearch;
import consulo.ui.ex.awt.tree.AsyncTreeModel;
import consulo.ui.ex.awt.tree.DefaultTreeExpander;
import consulo.ui.ex.awt.tree.SimpleNode;
import consulo.ui.ex.awt.tree.SimpleTree;
import consulo.ui.ex.awt.tree.StructureTreeModel;
import consulo.ui.ex.awt.tree.TreeModelAdapter;
import consulo.ui.ex.awt.tree.TreeUtil;
import consulo.ui.ex.awt.util.Alarm;
import consulo.ui.ex.toolWindow.ToolWindow;
import consulo.virtualFileSystem.VirtualFile;
import consulo.webBrowser.BrowserUtil;
import org.jspecify.annotations.Nullable;

import javax.swing.JPanel;
import javax.swing.JTree;
import javax.swing.event.TreeModelEvent;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeSelectionModel;
import java.awt.BorderLayout;
import java.awt.Component;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Tool window panel that shows the status of the GraphQL schemas discovered in the project.
 */
public class GraphQLSchemasPanel extends JPanel implements Disposable {
  private final Project project;
  private final String toolWindowId;
  private final MessageBusConnection connection;
  private final GraphQLSchemaContentTracker schemaModificationTracker;

  private GraphQLSchemaTreeStructure structure;
  private StructureTreeModel<GraphQLSchemaTreeStructure> model;
  private SimpleTree tree;

  private final Alarm updateAlarm = new Alarm(Alarm.ThreadToUse.SWING_THREAD, this);

  private final AtomicBoolean isInitialized = new AtomicBoolean();
  private volatile boolean scheduleUpdateEvents = true;

  @RequiredUIAccess
  public GraphQLSchemasPanel(Project project, String toolWindowId) {
    this.project = project;
    this.toolWindowId = toolWindowId;
    connection = project.getMessageBus().connect(this);
    schemaModificationTracker = GraphQLSchemaContentTracker.getInstance(project);

    setLayout(new BorderLayout());

    createTree();
    add(createToolPanel(), BorderLayout.WEST);
    add(createTreePanel(), BorderLayout.CENTER);

    subscribeToToolWindowEvents();
  }

  @Override
  public void dispose() {
    // disposed by tool window
  }

  private Component createTreePanel() {
    structure = new GraphQLSchemaTreeStructure(project);
    model = new StructureTreeModel<>(structure, this);

    AsyncTreeModel asyncModel = new AsyncTreeModel(model, this);
    asyncModel.addTreeModelListener(new AutoExpandSimpleNodeListener(tree));
    tree.setModel(asyncModel);

    connection.subscribe(GraphQLSchemaContentChangeListener.class, new GraphQLSchemaContentChangeListener() {
      @Override
      public void onSchemaChanged() {
        updateTree();
      }
    });

    connection.subscribe(GraphQLSchemaCacheChangeListener.class, new GraphQLSchemaCacheChangeListener() {
      @Override
      public void onSchemaCacheChanged() {
        updateTree();
      }
    });

    connection.subscribe(GraphQLConfigListener.class, new GraphQLConfigListener() {
      @Override
      public void onConfigurationChanged() {
        updateTree();
      }
    });

    // update tree in response to indexing changes
    connection.subscribe(DumbModeListener.class, new DumbModeListener() {
      @Override
      public void enteredDumbMode() {
        updateTree();
      }

      @Override
      public void exitDumbMode() {
        updateTree();
      }
    });

    connection.subscribe(ProfileChangeAdapter.class, new ProfileChangeAdapter() {
      @Override
      public void profileChanged(@Nullable InspectionProfile profile) {
        updateTree();
      }
    });

    JBScrollPane scrollPane = new JBScrollPane(tree);
    scrollPane.setBorder(IdeBorderFactory.createBorder(SideBorder.LEFT));
    return scrollPane;
  }

  private void subscribeToToolWindowEvents() {
    connection.subscribe(ToolWindowManagerListener.class, new ToolWindowManagerListener() {
      @Override
      public void stateChanged(ToolWindowManager toolWindowManager) {
        ToolWindow toolWindow = toolWindowManager.getToolWindow(toolWindowId);
        if (toolWindow == null) {
          return;
        }

        if (toolWindow.isVisible()) {
          scheduleUpdateEvents = true;
        }
        else {
          scheduleUpdateEvents = false;
          updateAlarm.cancelAllRequests();
        }
      }

      @Override
      public void toolWindowShown(ToolWindow toolWindow) {
        if (!toolWindow.getId().equals(toolWindowId)) {
          return;
        }

        scheduleUpdateEvents = true;
        updateTree();
      }
    });
  }

  private void createTree() {
    tree = new SimpleTree() {
      // tree implementation which only show selection when focused to prevent selection flash during updates (editor changes)
      @Override
      public boolean isRowSelected(int i) {
        return hasFocus() && super.isRowSelected(i);
      }

      @Override
      public boolean isPathSelected(TreePath treePath) {
        return hasFocus() && super.isPathSelected(treePath);
      }
    };
    tree.getEmptyText().setText(GraphQLLocalize.graphqlToolwindowDiscoveryNotCompleted());
    tree.getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
    tree.setRootVisible(false);
    tree.setShowsRootHandles(true);
    tree.setLargeModel(true);

    TreeUtil.installActions(tree);
    TreeSpeedSearch.installOn(tree);

    tree.addMouseListener(new PopupHandler() {
      @Override
      public void invokePopup(Component comp, int x, int y) {
        TreePath path = tree.getClosestPathForLocation(x, y);
        if (path == null) {
          return;
        }
        SimpleNode node = tree.getNodeFor(path);
        if (node instanceof GraphQLSchemaContextMenuNode contextMenuNode) {
          contextMenuNode.handleContextMenu(comp, x, y);
        }
      }
    });
  }

  @RequiredUIAccess
  private Component createToolPanel() {
    ActionManager actionManager = ActionManager.getInstance();
    DefaultActionGroup group = new DefaultActionGroup();

    group.add(new AnAction(
      GraphQLLocalize.graphqlActionAddSchemaConfigurationText(),
      GraphQLLocalize.graphqlActionAddsNewGraphqlConfigurationFileDescription(),
      PlatformIconGroup.generalAdd()
    ) {
      @RequiredUIAccess
      @Override
      public void actionPerformed(AnActionEvent e) {
        TreeDirectoryChooserDialog dialog =
          new TreeDirectoryChooserDialog(project, GraphQLLocalize.graphqlDialogTitleSelectGraphqlSchemaBaseDirectory());
        if (dialog.showAndGet()) {
          VirtualFile selectedDirectory = dialog.getSelectedDirectory();
          if (selectedDirectory != null) {
            GraphQLConfigFactory configFactory = GraphQLConfigFactory.getInstance(project);
            configFactory.createAndOpenConfigFile(selectedDirectory, true);
          }
        }
      }
    });

    group.add(new EditSelectedSchemaConfigurationAction());

    AnAction restartSchemaDiscoveryAction = actionManager.getAction(GraphQLRestartSchemaDiscoveryAction.ACTION_ID);
    if (restartSchemaDiscoveryAction != null) {
      group.add(restartSchemaDiscoveryAction);
    }

    group.add(new AnAction(
      GraphQLLocalize.graphqlActionSchemasPanelHelpText(),
      GraphQLLocalize.graphqlActionSchemasPanelOpenDocumentationDescription(),
      PlatformIconGroup.actionsHelp()
    ) {
      @RequiredUIAccess
      @Override
      public void actionPerformed(AnActionEvent e) {
        BrowserUtil.browse("https://github.com/JetBrains/js-graphql-intellij-plugin");
      }
    });

    CommonActionsManager actionsManager = CommonActionsManager.getInstance();
    DefaultTreeExpander treeExpander = new DefaultTreeExpander(tree);
    group.addSeparator();
    group.add(actionsManager.createExpandAllAction(treeExpander, tree));
    group.add(actionsManager.createCollapseAllAction(treeExpander, tree));

    ActionToolbar toolbar =
      actionManager.createActionToolbar(GraphQLToolWindow.GRAPHQL_TOOL_WINDOW_TOOLBAR, group, false);
    toolbar.setTargetComponent(this);
    return toolbar.getComponent();
  }

  private void updateTree() {
    if (!scheduleUpdateEvents) {
      return;
    }

    long startVersion = schemaModificationTracker.getModificationCount();

    updateAlarm.cancelAllRequests();
    updateAlarm.addRequest(
      () -> {
        // run the schema discovery on a pooled to prevent blocking of the UI thread by asking the nodes for heir child nodes
        // the schema caches will be ready when the UI thread then needs to show the tree nodes
        if (project.isDisposed()) {
          return;
        }

        try {
          long currentVersion = schemaModificationTracker.getModificationCount();
          if (isInitialized.compareAndSet(false, true) || startVersion == currentVersion) {
            model.invalidate();
          }
        }
        catch (IndexNotReadyException ignored) {
          // allowed to happen here -- retry will run later
        }
        catch (ProcessCanceledException ignored) {
        }
      }, 750, Application.get().getModalityStateForComponent(this)
    );
  }

  private final class EditSelectedSchemaConfigurationAction extends AnAction implements AnActionWithSyncUpdate {
    private EditSelectedSchemaConfigurationAction() {
      super(
        GraphQLLocalize.graphqlActionEditSelectedSchemaConfigurationText(),
        GraphQLLocalize.graphqlActionOpensGraphqlConfigFileForSelectedSchemaDescription(),
        PlatformIconGroup.generalSettings()
      );
    }

    @RequiredUIAccess
    @Override
    public void actionPerformed(AnActionEvent e) {
      GraphQLConfigSchemaNode selectedSchemaNode = getSelectedSchemaNode();
      if (selectedSchemaNode != null) {
        VirtualFile configFile = selectedSchemaNode.getConfigFile();
        if (configFile != null) {
          FileEditorManager.getInstance(project).openFileAsync(configFile, true);
        }
      }
    }

    @Override
    public void update(AnActionEvent e) {
      e.getPresentation().setEnabled(getSelectedSchemaNode() != null);
    }

    private @Nullable GraphQLConfigSchemaNode getSelectedSchemaNode() {
      SimpleNode node = tree.getSelectedNode();
      while (node != null) {
        if (node instanceof GraphQLConfigSchemaNode schemaNode) {
          return schemaNode;
        }
        node = node.getParent();
      }
      return null;
    }
  }

  private static final class AutoExpandSimpleNodeListener extends TreeModelAdapter {
    private final JTree myTree;

    private AutoExpandSimpleNodeListener(JTree tree) {
      myTree = tree;
    }

    @Override
    public void treeNodesInserted(TreeModelEvent event) {
      TreePath path = event.getTreePath();
      if (path == null) {
        return;
      }

      if (!myTree.isVisible(path) || !myTree.isExpanded(path)) {
        return;
      }

      for (Object child : event.getChildren()) {
        SimpleNode node = TreeUtil.getUserObject(SimpleNode.class, child);
        if (node != null && node.isAutoExpandNode()) {
          myTree.expandPath(path.pathByAddingChild(child));
        }
      }
    }
  }
}
