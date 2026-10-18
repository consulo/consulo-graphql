/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.project.schemastatus;

import com.intellij.lang.jsgraphql.GraphQLUtil;
import com.intellij.lang.jsgraphql.icons.GraphQLIcons;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLConfigEndpoint;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLProjectConfig;
import com.intellij.lang.jsgraphql.ide.introspection.GraphQLIntrospectionService;
import com.intellij.lang.jsgraphql.ide.project.toolwindow.GraphQLToolWindow;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import consulo.localize.LocalizeValue;
import consulo.platform.base.icon.PlatformIconGroup;
import consulo.project.Project;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.ui.ex.action.ActionManager;
import consulo.ui.ex.action.ActionPopupMenu;
import consulo.ui.ex.action.AnAction;
import consulo.ui.ex.action.AnActionEvent;
import consulo.ui.ex.action.DefaultActionGroup;
import consulo.ui.ex.awt.tree.CachingSimpleNode;
import consulo.ui.ex.awt.tree.SimpleNode;
import consulo.ui.ex.awt.tree.SimpleTree;
import org.jspecify.annotations.Nullable;

import java.awt.Component;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.util.Collections;
import java.util.List;

/**
 * Tree node which provides a schema endpoints list
 */
public class GraphQLSchemaEndpointsListNode extends CachingSimpleNode {

  private final Project myProject;
  private final List<GraphQLConfigEndpoint> endpoints;

  public GraphQLSchemaEndpointsListNode(
    Project project,
    @Nullable SimpleNode parent,
    @Nullable GraphQLProjectConfig projectConfig
  ) {
    super(project, parent);
    myProject = project;
    endpoints = projectConfig != null ? projectConfig.getEndpoints() : Collections.emptyList();

    myName = GraphQLLocalize.graphqlToolwindowSchemaEndpointsListNodeName().get();
    setIcon(PlatformIconGroup.nodesWebfolder());
  }

  @Override
  public SimpleNode[] buildChildren() {
    if (endpoints.isEmpty()) {
      return new SimpleNode[]{new DefaultEndpointNode(myProject)};
    }
    else {
      return endpoints.stream()
        .map(endpoint -> new ConfigurableEndpointNode(myProject, this, endpoint))
        .toArray(SimpleNode[]::new);
    }
  }

  @Override
  public boolean isAutoExpandNode() {
    return true;
  }

  private static class ConfigurableEndpointNode extends SimpleNode implements GraphQLSchemaContextMenuNode {
    private final Project myProject;
    private final GraphQLConfigEndpoint endpoint;

    ConfigurableEndpointNode(
      Project project,
      SimpleNode parent,
      GraphQLConfigEndpoint endpoint
    ) {
      super(parent);
      myProject = project;
      this.endpoint = endpoint;

      myName = endpoint.getDisplayName();
      getTemplatePresentation().setTooltip(GraphQLLocalize.graphqlTooltipEndpointsPerformIntrospectionQueriesMutations().get());
      String url = endpoint.getUrl();
      if (url != null && !url.equalsIgnoreCase(endpoint.getDisplayName())) {
        getTemplatePresentation().setLocationString(url);
      }
      setIcon(GraphQLIcons.UI.GraphQLNode);
    }

    @Override
    public void handleDoubleClickOrEnter(SimpleTree tree, InputEvent inputEvent) {
      if (inputEvent instanceof MouseEvent mouseEvent) {
        showPopup(mouseEvent.getComponent(), mouseEvent.getX(), mouseEvent.getY());
      }
    }

    @Override
    public void handleContextMenu(@Nullable Component component, int x, int y) {
      showPopup(component, x, y);
    }

    @SuppressWarnings("deprecation")
    private void showPopup(@Nullable Component component, int x, int y) {
      DefaultActionGroup group = new DefaultActionGroup();
      group.add(new AnAction(
        GraphQLLocalize.graphqlToolwindowActionIntrospectEndpoint(),
        LocalizeValue.empty(),
        PlatformIconGroup.actionsRefresh()
      ) {
        @RequiredUIAccess
        @Override
        public void actionPerformed(AnActionEvent e) {
          GraphQLIntrospectionService.getInstance(myProject).performIntrospectionQuery(endpoint);
        }
      });

      group.add(new AnAction(
        GraphQLLocalize.graphqlToolwindowActionCreateScratch(),
        LocalizeValue.empty(),
        GraphQLIcons.Files.GraphQLScratch
      ) {
        @RequiredUIAccess
        @Override
        public void actionPerformed(AnActionEvent e) {
          GraphQLUtil.createScratchFromEndpoint(myProject, endpoint, true);
        }
      });

      ActionPopupMenu popupMenu =
        ActionManager.getInstance().createActionPopupMenu(GraphQLToolWindow.GRAPHQL_TOOL_WINDOW_POPUP, group);
      popupMenu.getComponent().show(component, x, y);
    }

    @Override
    public SimpleNode[] getChildren() {
      return NO_CHILDREN;
    }

    @Override
    public boolean isAlwaysLeaf() {
      return true;
    }
  }

  private static class DefaultEndpointNode extends SimpleNode {
    DefaultEndpointNode(Project project) {
      super(project);
      myName = GraphQLLocalize.graphqlToolwindowSchemaEndpointsDefaultNodeName().get();
      getTemplatePresentation().setTooltip(GraphQLLocalize.graphqlTooltipEndpointsPerformIntrospectionQueriesMutations().get());
      setIcon(PlatformIconGroup.generalInformation());
    }

    @Override
    public SimpleNode[] getChildren() {
      return NO_CHILDREN;
    }

    @Override
    public boolean isAlwaysLeaf() {
      return true;
    }
  }
}
