/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.project.schemastatus;

import com.intellij.lang.jsgraphql.ide.validation.inspections.GraphQLInspection;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import com.intellij.lang.jsgraphql.schema.GraphQLSchemaInfo;
import com.intellij.lang.jsgraphql.schema.GraphQLTypeDefinitionUtil;
import com.intellij.lang.jsgraphql.types.GraphQLError;
import com.intellij.lang.jsgraphql.types.language.Node;
import consulo.platform.base.icon.PlatformIconGroup;
import consulo.project.Project;
import consulo.ui.ex.awt.tree.CachingSimpleNode;
import consulo.ui.ex.awt.tree.SimpleNode;

import java.util.ArrayList;
import java.util.List;

/**
 * Tree node with children for each error in a GraphQL schema
 */
public class GraphQLSchemaErrorsListNode extends CachingSimpleNode {
  private final Project myProject;
  private final GraphQLSchemaInfo schemaInfo;

  public GraphQLSchemaErrorsListNode(Project project, SimpleNode parent, GraphQLSchemaInfo schemaInfo) {
    super(project, parent);
    myProject = project;
    this.schemaInfo = schemaInfo;

    myName = GraphQLLocalize.graphqlToolwindowSchemaErrorsListNodeName().get();
    setIcon(PlatformIconGroup.nodesFolder());
  }

  @Override
  public SimpleNode[] buildChildren() {
    List<SimpleNode> children = new ArrayList<>();
    for (GraphQLError error : schemaInfo.getErrors(myProject)) {
      Node<?> node = error.getNode();
      if (error.getInspectionClass() != null &&
          !GraphQLInspection.isToolEnabled(
            myProject,
            error.getInspectionClass(),
            node != null ? GraphQLTypeDefinitionUtil.findElement(node, myProject) : null
          )
      ) {
        continue;
      }
      children.add(new GraphQLSchemaErrorNode(myProject, this, error));
    }
    if (children.isEmpty()) {
      SimpleNode noErrors = new SimpleNode(this) {
        @Override
        public SimpleNode[] getChildren() {
          return NO_CHILDREN;
        }

        @Override
        public String getName() {
          return GraphQLLocalize.graphqlToolwindowSchemaErrorsListNodeEmptyErrors().get();
        }
      };
      noErrors.setIcon(PlatformIconGroup.generalInspectionsok());
      children.add(noErrors);
    }
    return children.toArray(SimpleNode[]::new);
  }

  @Override
  public boolean isAutoExpandNode() {
    return true;
  }
}
