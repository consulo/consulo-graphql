package com.intellij.lang.jsgraphql.schema.builder;

import com.intellij.lang.jsgraphql.types.language.DirectiveDefinition;

import java.util.List;

public final class GraphQLDirectiveTypeCompositeDefinition extends GraphQLCompositeDefinition<DirectiveDefinition> {
  @Override
  protected DirectiveDefinition mergeDefinitions(List<DirectiveDefinition> sourceDefinitions) {
    return sourceDefinitions.get(0).transform(builder -> builder.sourceNodes(sourceDefinitions));
  }
}
