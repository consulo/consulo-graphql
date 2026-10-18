/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.project.schemastatus;

import com.intellij.lang.jsgraphql.icons.GraphQLIcons;
import com.intellij.lang.jsgraphql.ide.resolve.GraphQLScopeProvider;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import com.intellij.lang.jsgraphql.schema.GraphQLSchemaInfo;
import com.intellij.lang.jsgraphql.schema.GraphQLSchemaProvider;
import consulo.application.ReadAction;
import consulo.language.psi.scope.GlobalSearchScope;
import consulo.project.Project;
import consulo.ui.ex.awt.tree.CachingSimpleNode;
import consulo.ui.ex.awt.tree.SimpleNode;
import consulo.util.lang.StringUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * Tree node that represents the default project schema when no config files exist
 */
public class GraphQLDefaultSchemaNode extends CachingSimpleNode {
  private final Project myProject;
  private final GraphQLSchemaInfo schemaInfo;

  public GraphQLDefaultSchemaNode(Project project, GraphQLSchemasRootNode parent) {
    super(project, parent);
    myProject = project;

    myName = GraphQLLocalize.graphqlToolwindowDefaultSchemaNodeName().get();
    getPresentation().setLocationString(StringUtil.notNullize(project.getPresentableUrl()));
    getPresentation().setIcon(GraphQLIcons.Files.GraphQLSchema);

    GlobalSearchScope globalScope = ReadAction.compute(() -> GraphQLScopeProvider.getInstance(project).getGlobalScope());
    schemaInfo = GraphQLSchemaProvider.getInstance(myProject).getCachedSchemaInfo(globalScope);
  }

  @Override
  public SimpleNode[] buildChildren() {
    List<SimpleNode> children = new ArrayList<>();
    children.add(new GraphQLSchemaContentNode(myProject, this, schemaInfo));
    children.add(new GraphQLSchemaErrorsListNode(myProject, this, schemaInfo));
    children.add(new GraphQLSchemaEndpointsListNode(myProject, this, null));
    return children.toArray(SimpleNode[]::new);
  }

  @Override
  public boolean isAutoExpandNode() {
    return true;
  }

  @Override
  public Object[] getEqualityObjects() {
    return new Object[]{"Default schema", schemaInfo};
  }
}
