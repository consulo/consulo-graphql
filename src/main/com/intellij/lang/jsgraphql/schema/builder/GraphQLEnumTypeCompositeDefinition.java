package com.intellij.lang.jsgraphql.schema.builder;

import com.intellij.lang.jsgraphql.types.language.Directive;
import com.intellij.lang.jsgraphql.types.language.EnumTypeDefinition;
import com.intellij.lang.jsgraphql.types.language.EnumTypeExtensionDefinition;
import com.intellij.lang.jsgraphql.types.language.EnumValueDefinition;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class GraphQLEnumTypeCompositeDefinition
  extends GraphQLExtendableCompositeDefinition<EnumTypeDefinition, EnumTypeExtensionDefinition> {

  @Override
  protected EnumTypeDefinition mergeDefinitions(List<EnumTypeDefinition> sourceDefinitions) {
    List<Directive> directives = new ArrayList<>();
    Map<String, EnumValueDefinition> enumValueDefinitions = new LinkedHashMap<>();

    for (EnumTypeDefinition definition : sourceDefinitions) {
      directives.addAll(definition.getDirectives());
      GraphQLRegistryBuilderUtil.mergeNodes(enumValueDefinitions, GraphQLRegistryBuilderUtil.mapNamedNodesByKey(definition.getEnumValueDefinitions()));
    }

    return sourceDefinitions.get(0).transform(builder ->
      builder
        .directives(directives)
        .enumValueDefinitions(new ArrayList<>(enumValueDefinitions.values()))
        .sourceNodes(sourceDefinitions)
    );
  }
}
