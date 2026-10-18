package com.intellij.lang.jsgraphql.schema.builder;

import com.intellij.lang.jsgraphql.types.language.Directive;
import com.intellij.lang.jsgraphql.types.language.Type;
import com.intellij.lang.jsgraphql.types.language.UnionTypeDefinition;
import com.intellij.lang.jsgraphql.types.language.UnionTypeExtensionDefinition;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@SuppressWarnings("rawtypes")
public final class GraphQLUnionTypeCompositeDefinition
  extends GraphQLExtendableCompositeDefinition<UnionTypeDefinition, UnionTypeExtensionDefinition> {

  @Override
  protected UnionTypeDefinition mergeDefinitions(List<UnionTypeDefinition> sourceDefinitions) {
    List<Directive> directives = new ArrayList<>();
    Map<String, Type> memberTypes = new LinkedHashMap<>();

    for (UnionTypeDefinition definition : sourceDefinitions) {
      directives.addAll(definition.getDirectives());
      GraphQLRegistryBuilderUtil.mergeNodes(memberTypes, GraphQLRegistryBuilderUtil.mapTypeNodesByKey(definition.getMemberTypes()));
    }

    return sourceDefinitions.get(0).transform(builder ->
      builder
        .directives(directives)
        .memberTypes(new ArrayList<>(memberTypes.values()))
        .sourceNodes(sourceDefinitions)
    );
  }
}
