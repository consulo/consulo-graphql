/*
 *  Copyright (c) 2015-present, Jim Kynde Meyer
 *  All rights reserved.
 *
 *  This source code is licensed under the MIT license found in the
 *  LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.editor;

import com.intellij.lang.jsgraphql.GraphQLLanguage;
import com.intellij.lang.jsgraphql.ide.formatter.GraphQLBlock;
import com.intellij.lang.jsgraphql.psi.GraphQLElementTypes;
import consulo.annotation.access.RequiredReadAction;
import consulo.annotation.component.ExtensionImpl;
import consulo.document.Document;
import consulo.document.util.TextRange;
import consulo.language.Language;
import consulo.language.ast.ASTNode;
import consulo.language.editor.folding.FoldingBuilder;
import consulo.language.editor.folding.FoldingDescriptor;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

@ExtensionImpl
public final class GraphQLFoldingBuilder implements FoldingBuilder {

  @Override
  @RequiredReadAction
  public @Nullable String getPlaceholderText(ASTNode node) {
    final ASTNode first = node.getFirstChildNode();
    final ASTNode last = node.getLastChildNode();
    if (first != null && last != null) {
      return first.getText() + "..." + last.getText();
    }
    return "{...}";
  }

  @Override
  @RequiredReadAction
  public FoldingDescriptor[] buildFoldRegions(ASTNode node, Document document) {
    List<FoldingDescriptor> list = new ArrayList<>();
    buildFolding(node, list);
    FoldingDescriptor[] descriptors = new FoldingDescriptor[list.size()];
    return list.toArray(descriptors);
  }

  private static void buildFolding(ASTNode node, List<FoldingDescriptor> list) {
    boolean isBlock = GraphQLBlock.INDENT_PARENTS.contains(node.getElementType());
    if (GraphQLElementTypes.BLOCK_STRING.equals(node.getElementType())) {
      isBlock = true;
    }
    if (isBlock && !node.getTextRange().isEmpty()) {
      final TextRange range = node.getTextRange();
      list.add(new FoldingDescriptor(node, range));
    }
    for (ASTNode child : node.getChildren(null)) {
      buildFolding(child, list);
    }
  }

  @Override
  @RequiredReadAction
  public boolean isCollapsedByDefault(ASTNode node) {
    return false;
  }

  @Override
  public Language getLanguage() {
    return GraphQLLanguage.INSTANCE;
  }
}
