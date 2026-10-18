package com.intellij.lang.jsgraphql.schema.builder;

import com.intellij.lang.jsgraphql.types.language.Directive;
import com.intellij.lang.jsgraphql.types.language.FieldDefinition;
import com.intellij.lang.jsgraphql.types.language.InterfaceTypeDefinition;
import com.intellij.lang.jsgraphql.types.language.InterfaceTypeExtensionDefinition;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class GraphQLInterfaceTypeCompositeDefinition
  extends GraphQLExtendableCompositeDefinition<InterfaceTypeDefinition, InterfaceTypeExtensionDefinition> {

  @Override
  protected InterfaceTypeDefinition mergeDefinitions(List<InterfaceTypeDefinition> sourceDefinitions) {
    List<Directive> directives = new ArrayList<>();
    Map<String, FieldDefinition> fieldDefinitions = new LinkedHashMap<>();

    for (InterfaceTypeDefinition definition : sourceDefinitions) {
      directives.addAll(definition.getDirectives());
      GraphQLRegistryBuilderUtil.mergeNodes(fieldDefinitions, GraphQLRegistryBuilderUtil.mapNamedNodesByKey(definition.getFieldDefinitions()));
    }

    return sourceDefinitions.get(0).transform(builder ->
      builder
        .directives(directives)
        .definitions(new ArrayList<>(fieldDefinitions.values()))
        .sourceNodes(sourceDefinitions)
    );
  }
}
