/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.project.schemastatus;

import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigProvider;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLConfig;
import consulo.application.dumb.IndexNotReadyException;
import consulo.project.DumbService;
import consulo.project.Project;
import consulo.ui.ex.awt.tree.SimpleNode;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Root node in the GraphQL schemas status tree.
 * Has a child node for each schema, and if no schemas have been configured a single node representing the default project-wide schema.
 */
public class GraphQLSchemasRootNode extends SimpleNode {
  private final Project myProject;

  public GraphQLSchemasRootNode(Project project) {
    super(project);
    myProject = project;
  }

  @Override
  public SimpleNode[] getChildren() {
    try {
      GraphQLConfigProvider provider = GraphQLConfigProvider.getInstance(myProject);
      if (DumbService.getInstance(myProject).isDumb() || !provider.isInitialized()) {
        // empty the tree view during indexing and until the config has been initialized
        return NO_CHILDREN;
      }
      List<SimpleNode> children = new ArrayList<>();
      for (GraphQLConfig config : provider.getAllConfigs()) {
        children.add(new GraphQLConfigSchemaNode(myProject, this, config, null));
      }
      if (children.isEmpty()) {
        children.add(new GraphQLDefaultSchemaNode(myProject, this));
      }
      children.sort(Comparator.comparing(SimpleNode::getName, Comparator.nullsFirst(Comparator.naturalOrder())));
      return children.toArray(SimpleNode[]::new);
    }
    catch (IndexNotReadyException e) {
      return NO_CHILDREN;
    }
  }

  @Override
  public boolean isAutoExpandNode() {
    return true;
  }
}
