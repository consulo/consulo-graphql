package com.intellij.lang.jsgraphql.schema.builder;

import com.intellij.lang.jsgraphql.types.language.Directive;
import com.intellij.lang.jsgraphql.types.language.FieldDefinition;
import com.intellij.lang.jsgraphql.types.language.ObjectTypeDefinition;
import com.intellij.lang.jsgraphql.types.language.ObjectTypeExtensionDefinition;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class GraphQLObjectTypeCompositeDefinition
  extends GraphQLExtendableCompositeDefinition<ObjectTypeDefinition, ObjectTypeExtensionDefinition> {

  @Override
  protected ObjectTypeDefinition mergeDefinitions(List<ObjectTypeDefinition> sourceDefinitions) {
    List<Directive> directives = new ArrayList<>();
    Map<String, FieldDefinition> fieldDefinitions = new LinkedHashMap<>();

    for (ObjectTypeDefinition definition : sourceDefinitions) {
      directives.addAll(definition.getDirectives());
      GraphQLRegistryBuilderUtil.mergeNodes(fieldDefinitions, GraphQLRegistryBuilderUtil.mapNamedNodesByKey(definition.getFieldDefinitions()));
    }

    return sourceDefinitions.get(0).transform(builder ->
      builder
        .directives(directives)
        .fieldDefinitions(new ArrayList<>(fieldDefinitions.values()))
        .sourceNodes(sourceDefinitions)
    );
  }
}
