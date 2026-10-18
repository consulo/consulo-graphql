/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.project.schemastatus;

import com.intellij.lang.jsgraphql.icons.GraphQLIcons;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLConfig;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLProjectConfig;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import com.intellij.lang.jsgraphql.schema.GraphQLSchemaInfo;
import com.intellij.lang.jsgraphql.schema.GraphQLSchemaProvider;
import consulo.application.ReadAction;
import consulo.application.dumb.IndexNotReadyException;
import consulo.language.psi.scope.GlobalSearchScope;
import consulo.platform.base.icon.PlatformIconGroup;
import consulo.project.Project;
import consulo.ui.ex.awt.tree.CachingSimpleNode;
import consulo.ui.ex.awt.tree.SimpleNode;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Tree node that represents a graphql-config schema
 */
public class GraphQLConfigSchemaNode extends CachingSimpleNode {

  private final Project myProject;
  private final GraphQLConfig config;
  private final @Nullable GraphQLProjectConfig usedProjectConfig;
  private final @Nullable GraphQLSchemaInfo schemaInfo;
  private final boolean performSchemaDiscovery;
  private final boolean isProjectLevelNode;

  public GraphQLConfigSchemaNode(
    Project project,
    SimpleNode parent,
    GraphQLConfig config,
    @Nullable GraphQLProjectConfig projectConfig
  ) {
    super(project, parent);
    myProject = project;
    this.config = config;

    if (projectConfig != null) {
      myName = projectConfig.getName();
    }
    else {
      String path = config.getDir().getPath();
      myName = path.substring(path.lastIndexOf('/') + 1);
    }
    isProjectLevelNode = projectConfig != null;
    getPresentation().setIcon(GraphQLIcons.Files.GraphQLSchema);

    if (projectConfig == null) {
      getPresentation().setLocationString(config.getDir().getPresentableUrl());
    }

    GraphQLProjectConfig defaultProjectConfig = null;
    if (!isProjectLevelNode && config.hasOnlyDefaultProject()) {
      defaultProjectConfig = config.getDefault();
    }

    performSchemaDiscovery = isProjectLevelNode || defaultProjectConfig != null;

    if (performSchemaDiscovery) {
      GraphQLProjectConfig discoveryConfig = projectConfig != null ? projectConfig : defaultProjectConfig;
      usedProjectConfig = discoveryConfig;
      GlobalSearchScope scope = ReadAction.compute(() -> discoveryConfig.getSchemaScope());
      schemaInfo = GraphQLSchemaProvider.getInstance(myProject).getCachedSchemaInfo(scope);
    }
    else {
      schemaInfo = null;
      usedProjectConfig = null;
    }
  }

  public @Nullable VirtualFile getConfigFile() {
    VirtualFile file = usedProjectConfig != null ? usedProjectConfig.getFile() : null;
    return file != null ? file : config.getFile();
  }

  @Override
  public SimpleNode[] buildChildren() {
    List<SimpleNode> children = new ArrayList<>();
    if (performSchemaDiscovery && schemaInfo != null) {
      children.add(new GraphQLSchemaContentNode(myProject, this, schemaInfo));
      children.add(new GraphQLSchemaErrorsListNode(myProject, this, schemaInfo));
    }
    if (!isProjectLevelNode && !config.hasOnlyDefaultProject()) {
      children.add(new GraphQLConfigProjectsNode(this));
    }
    if (usedProjectConfig != null) {
      children.add(new GraphQLSchemaEndpointsListNode(myProject, this, usedProjectConfig));
    }
    return children.toArray(SimpleNode[]::new);
  }

  @Override
  public Object[] getEqualityObjects() {
    return new Object[]{config, schemaInfo};
  }

  private static class GraphQLConfigProjectsNode extends CachingSimpleNode {
    private final GraphQLConfigSchemaNode parent;

    GraphQLConfigProjectsNode(GraphQLConfigSchemaNode parent) {
      super(parent.myProject, parent);
      this.parent = parent;

      myName = GraphQLLocalize.graphqlToolwindowProjectsNodeName().get();
      setIcon(PlatformIconGroup.nodesFolder());
    }

    @Override
    protected SimpleNode[] buildChildren() {
      try {
        GraphQLConfig config = parent.config;
        List<SimpleNode> children = new ArrayList<>();
        for (GraphQLProjectConfig projectConfig : config.getProjects().values()) {
          children.add(new GraphQLConfigSchemaNode(parent.myProject, this, config, projectConfig));
        }
        return children.toArray(SimpleNode[]::new);
      }
      catch (IndexNotReadyException ignored) {
        // entered "dumb" mode, so just return no children as the tree view will be rebuilt as empty shortly (GraphQLSchemasRootNode)
        return NO_CHILDREN;
      }
    }

    @Override
    public boolean isAutoExpandNode() {
      return true;
    }
  }
}
