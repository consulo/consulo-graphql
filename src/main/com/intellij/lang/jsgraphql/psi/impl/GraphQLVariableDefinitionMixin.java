package com.intellij.lang.jsgraphql.psi.impl;

import consulo.language.ast.ASTNode;
import com.intellij.lang.jsgraphql.psi.GraphQLVariableDefinition;
import com.intellij.lang.jsgraphql.schema.GraphQLSchemaUtil;
import com.intellij.lang.jsgraphql.types.schema.GraphQLType;
import org.jspecify.annotations.Nullable;

public abstract class GraphQLVariableDefinitionMixin extends GraphQLElementImpl implements GraphQLVariableDefinition {

  public GraphQLVariableDefinitionMixin(ASTNode node) {
    super(node);
  }

  @Override
  public @Nullable GraphQLType getTypeScope() {
    return GraphQLSchemaUtil.computeDeclaredType(this);
  }
}
