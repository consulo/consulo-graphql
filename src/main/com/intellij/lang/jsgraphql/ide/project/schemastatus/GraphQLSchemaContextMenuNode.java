package com.intellij.lang.jsgraphql.ide.project.schemastatus;

import org.jspecify.annotations.Nullable;

import java.awt.Component;

public interface GraphQLSchemaContextMenuNode {
  void handleContextMenu(@Nullable Component component, int x, int y);
}
