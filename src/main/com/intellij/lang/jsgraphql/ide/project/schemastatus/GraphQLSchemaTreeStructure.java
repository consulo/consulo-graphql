package com.intellij.lang.jsgraphql.ide.project.schemastatus;

import consulo.project.Project;
import consulo.ui.ex.awt.tree.SimpleTreeStructure;

public class GraphQLSchemaTreeStructure extends SimpleTreeStructure {

  private final GraphQLSchemasRootNode root;

  public GraphQLSchemaTreeStructure(Project project) {
    root = new GraphQLSchemasRootNode(project);
  }

  @Override
  public GraphQLSchemasRootNode getRootElement() {
    return root;
  }
}
