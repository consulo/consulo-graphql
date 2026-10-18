package com.intellij.lang.jsgraphql.schema.builder;

import com.intellij.lang.jsgraphql.types.language.Directive;
import com.intellij.lang.jsgraphql.types.language.OperationTypeDefinition;
import com.intellij.lang.jsgraphql.types.language.SchemaDefinition;
import com.intellij.lang.jsgraphql.types.language.SchemaExtensionDefinition;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class GraphQLSchemaTypeCompositeDefinition
  extends GraphQLExtendableCompositeDefinition<SchemaDefinition, SchemaExtensionDefinition> {

  @Override
  protected SchemaDefinition mergeDefinitions(List<SchemaDefinition> sourceDefinitions) {
    List<Directive> directives = new ArrayList<>();
    Map<String, OperationTypeDefinition> operationTypeDefinitions = new LinkedHashMap<>();

    for (SchemaDefinition definition : sourceDefinitions) {
      directives.addAll(definition.getDirectives());
      GraphQLRegistryBuilderUtil.mergeNodes(operationTypeDefinitions, GraphQLRegistryBuilderUtil.mapNamedNodesByKey(definition.getOperationTypeDefinitions()));
    }

    return sourceDefinitions.get(0).transform(builder ->
      builder
        .directives(directives)
        .operationTypeDefinitions(new ArrayList<>(operationTypeDefinitions.values()))
        .sourceNodes(sourceDefinitions)
    );
  }
}
