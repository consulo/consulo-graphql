package com.intellij.lang.jsgraphql.schema.builder;

import com.intellij.lang.jsgraphql.types.language.Directive;
import com.intellij.lang.jsgraphql.types.language.ScalarTypeDefinition;
import com.intellij.lang.jsgraphql.types.language.ScalarTypeExtensionDefinition;

import java.util.ArrayList;
import java.util.List;

public final class GraphQLScalarTypeCompositeDefinition
  extends GraphQLExtendableCompositeDefinition<ScalarTypeDefinition, ScalarTypeExtensionDefinition> {

  @Override
  protected ScalarTypeDefinition mergeDefinitions(List<ScalarTypeDefinition> sourceDefinitions) {
    List<Directive> directives = new ArrayList<>();

    for (ScalarTypeDefinition definition : sourceDefinitions) {
      directives.addAll(definition.getDirectives());
    }

    return sourceDefinitions.get(0).transform(builder ->
      builder
        .directives(directives)
        .sourceNodes(sourceDefinitions)
    );
  }
}
