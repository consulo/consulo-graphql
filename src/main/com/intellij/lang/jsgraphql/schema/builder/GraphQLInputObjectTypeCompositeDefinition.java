package com.intellij.lang.jsgraphql.schema.builder;

import com.intellij.lang.jsgraphql.types.language.Directive;
import com.intellij.lang.jsgraphql.types.language.InputObjectTypeDefinition;
import com.intellij.lang.jsgraphql.types.language.InputObjectTypeExtensionDefinition;
import com.intellij.lang.jsgraphql.types.language.InputValueDefinition;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class GraphQLInputObjectTypeCompositeDefinition
  extends GraphQLExtendableCompositeDefinition<InputObjectTypeDefinition, InputObjectTypeExtensionDefinition> {

  @Override
  protected InputObjectTypeDefinition mergeDefinitions(List<InputObjectTypeDefinition> sourceDefinitions) {
    List<Directive> directives = new ArrayList<>();
    Map<String, InputValueDefinition> inputValueDefinitions = new LinkedHashMap<>();

    for (InputObjectTypeDefinition definition : sourceDefinitions) {
      directives.addAll(definition.getDirectives());
      GraphQLRegistryBuilderUtil.mergeNodes(inputValueDefinitions, GraphQLRegistryBuilderUtil.mapNamedNodesByKey(definition.getInputValueDefinitions()));
    }

    return sourceDefinitions.get(0).transform(builder ->
      builder
        .directives(directives)
        .inputValueDefinitions(new ArrayList<>(inputValueDefinitions.values()))
        .sourceNodes(sourceDefinitions)
    );
  }
}
