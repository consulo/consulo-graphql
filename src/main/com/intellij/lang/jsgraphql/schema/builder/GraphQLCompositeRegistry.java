package com.intellij.lang.jsgraphql.schema.builder;

import com.intellij.lang.jsgraphql.schema.GraphQLTypeDefinitionUtil;
import com.intellij.lang.jsgraphql.types.GraphQLError;
import com.intellij.lang.jsgraphql.types.GraphQLException;
import com.intellij.lang.jsgraphql.types.language.Definition;
import com.intellij.lang.jsgraphql.types.language.DirectiveDefinition;
import com.intellij.lang.jsgraphql.types.language.Document;
import com.intellij.lang.jsgraphql.types.language.EnumTypeDefinition;
import com.intellij.lang.jsgraphql.types.language.EnumTypeExtensionDefinition;
import com.intellij.lang.jsgraphql.types.language.InputObjectTypeDefinition;
import com.intellij.lang.jsgraphql.types.language.InputObjectTypeExtensionDefinition;
import com.intellij.lang.jsgraphql.types.language.InterfaceTypeDefinition;
import com.intellij.lang.jsgraphql.types.language.InterfaceTypeExtensionDefinition;
import com.intellij.lang.jsgraphql.types.language.NamedNode;
import com.intellij.lang.jsgraphql.types.language.ObjectTypeDefinition;
import com.intellij.lang.jsgraphql.types.language.ObjectTypeExtensionDefinition;
import com.intellij.lang.jsgraphql.types.language.OperationTypeDefinition;
import com.intellij.lang.jsgraphql.types.language.SDLDefinition;
import com.intellij.lang.jsgraphql.types.language.ScalarTypeDefinition;
import com.intellij.lang.jsgraphql.types.language.ScalarTypeExtensionDefinition;
import com.intellij.lang.jsgraphql.types.language.SchemaDefinition;
import com.intellij.lang.jsgraphql.types.language.SchemaExtensionDefinition;
import com.intellij.lang.jsgraphql.types.language.TypeDefinition;
import com.intellij.lang.jsgraphql.types.language.UnionTypeDefinition;
import com.intellij.lang.jsgraphql.types.language.UnionTypeExtensionDefinition;
import com.intellij.lang.jsgraphql.types.schema.idl.SchemaExtensionsChecker;
import com.intellij.lang.jsgraphql.types.schema.idl.TypeDefinitionRegistry;
import com.intellij.lang.jsgraphql.types.schema.idl.errors.DirectiveRedefinitionError;
import com.intellij.lang.jsgraphql.types.schema.idl.errors.SchemaProblem;
import com.intellij.lang.jsgraphql.types.schema.idl.errors.SchemaRedefinitionError;
import com.intellij.lang.jsgraphql.types.schema.idl.errors.TypeRedefinitionError;
import consulo.application.progress.ProgressManager;
import consulo.logging.Logger;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@SuppressWarnings("rawtypes")
public final class GraphQLCompositeRegistry {
  private static final Logger LOG = Logger.getInstance(GraphQLCompositeRegistry.class);

  private final Map<String, GraphQLCompositeDefinition<?>> namedCompositeDefinitions = new LinkedHashMap<>();
  private final GraphQLSchemaTypeCompositeDefinition schemaCompositeDefinition = new GraphQLSchemaTypeCompositeDefinition();

  public void merge(TypeDefinitionRegistry source) throws GraphQLException {
    if (source.schemaDefinition().isPresent()) {
      addTypeDefinition(source.schemaDefinition().get());
    }

    for (TypeDefinition definition : source.types().values()) {
      addTypeDefinition(definition);
    }
    for (DirectiveDefinition definition : source.getDirectiveDefinitions().values()) {
      addTypeDefinition(definition);
    }
    for (ScalarTypeDefinition definition : source.scalars().values()) {
      addTypeDefinition(definition);
    }

    for (SchemaExtensionDefinition definition : source.getSchemaExtensionDefinitions()) {
      addExtensionDefinition(definition);
    }

    List<Map<String, ? extends List<? extends SDLDefinition<?>>>> extensions = List.of(
      source.objectTypeExtensions(),
      source.interfaceTypeExtensions(),
      source.unionTypeExtensions(),
      source.enumTypeExtensions(),
      source.scalarTypeExtensions(),
      source.inputObjectTypeExtensions()
    );
    for (Map<String, ? extends List<? extends SDLDefinition<?>>> extensionsByName : extensions) {
      for (List<? extends SDLDefinition<?>> definitions : extensionsByName.values()) {
        for (SDLDefinition<?> definition : definitions) {
          addExtensionDefinition(definition);
        }
      }
    }
  }

  private @Nullable GraphQLCompositeDefinition<?> getCompositeDefinition(SDLDefinition<?> definition) {
    if (definition instanceof SchemaDefinition) {
      return schemaCompositeDefinition;
    }
    if (!(definition instanceof NamedNode<?> namedNode)) {
      return null;
    }
    String name = namedNode.getName();
    return name.isEmpty()
           ? null
           : namedCompositeDefinitions.computeIfAbsent(name, key -> createCompositeDefinition(definition));
  }

  private void addTypeDefinition(SDLDefinition<?> definition) {
    LOG.assertTrue(!GraphQLTypeDefinitionUtil.isExtensionDefinition(definition));

    GraphQLCompositeDefinition<?> builder = getCompositeDefinition(definition);
    if (builder == null) {
      return;
    }
    if (builder instanceof GraphQLDirectiveTypeCompositeDefinition directiveBuilder) {
      directiveBuilder.addDefinition(definition instanceof DirectiveDefinition d ? d : null);
    }
    else if (builder instanceof GraphQLEnumTypeCompositeDefinition enumBuilder) {
      enumBuilder.addDefinition(definition instanceof EnumTypeDefinition d ? d : null);
    }
    else if (builder instanceof GraphQLInputObjectTypeCompositeDefinition inputObjectBuilder) {
      inputObjectBuilder.addDefinition(definition instanceof InputObjectTypeDefinition d ? d : null);
    }
    else if (builder instanceof GraphQLInterfaceTypeCompositeDefinition interfaceBuilder) {
      interfaceBuilder.addDefinition(definition instanceof InterfaceTypeDefinition d ? d : null);
    }
    else if (builder instanceof GraphQLObjectTypeCompositeDefinition objectBuilder) {
      objectBuilder.addDefinition(definition instanceof ObjectTypeDefinition d ? d : null);
    }
    else if (builder instanceof GraphQLScalarTypeCompositeDefinition scalarBuilder) {
      scalarBuilder.addDefinition(definition instanceof ScalarTypeDefinition d ? d : null);
    }
    else if (builder instanceof GraphQLSchemaTypeCompositeDefinition schemaBuilder) {
      schemaBuilder.addDefinition(definition instanceof SchemaDefinition d ? d : null);
    }
    else if (builder instanceof GraphQLUnionTypeCompositeDefinition unionBuilder) {
      unionBuilder.addDefinition(definition instanceof UnionTypeDefinition d ? d : null);
    }
    else {
      LOG.error("Unknown builder type: " + builder.getClass().getName());
    }
  }

  private void addExtensionDefinition(SDLDefinition<?> definition) {
    LOG.assertTrue(GraphQLTypeDefinitionUtil.isExtensionDefinition(definition));

    if (!(getCompositeDefinition(definition) instanceof GraphQLExtendableCompositeDefinition<?, ?> builder)) {
      return;
    }

    if (builder instanceof GraphQLEnumTypeCompositeDefinition enumBuilder) {
      enumBuilder.addExtension(definition instanceof EnumTypeExtensionDefinition d ? d : null);
    }
    else if (builder instanceof GraphQLInputObjectTypeCompositeDefinition inputObjectBuilder) {
      inputObjectBuilder.addExtension(definition instanceof InputObjectTypeExtensionDefinition d ? d : null);
    }
    else if (builder instanceof GraphQLInterfaceTypeCompositeDefinition interfaceBuilder) {
      interfaceBuilder.addExtension(definition instanceof InterfaceTypeExtensionDefinition d ? d : null);
    }
    else if (builder instanceof GraphQLObjectTypeCompositeDefinition objectBuilder) {
      objectBuilder.addExtension(definition instanceof ObjectTypeExtensionDefinition d ? d : null);
    }
    else if (builder instanceof GraphQLScalarTypeCompositeDefinition scalarBuilder) {
      scalarBuilder.addExtension(definition instanceof ScalarTypeExtensionDefinition d ? d : null);
    }
    else if (builder instanceof GraphQLSchemaTypeCompositeDefinition schemaBuilder) {
      schemaBuilder.addExtension(definition instanceof SchemaExtensionDefinition d ? d : null);
    }
    else if (builder instanceof GraphQLUnionTypeCompositeDefinition unionBuilder) {
      unionBuilder.addExtension(definition instanceof UnionTypeExtensionDefinition d ? d : null);
    }
    else {
      LOG.error("Unknown extension builder type: " + builder.getClass().getName());
    }
  }

  private void addDefinition(SDLDefinition<?> definition) {
    ProgressManager.checkCanceled();

    if (GraphQLTypeDefinitionUtil.isExtensionDefinition(definition)) {
      addExtensionDefinition(definition);
    }
    else {
      addTypeDefinition(definition);
    }
  }

  public void addFromDocument(Document document) {
    List<Definition> definitions = document.getDefinitions();
    for (Definition definition : definitions) {
      if (definition instanceof SDLDefinition<?> sdlDefinition) {
        addDefinition(sdlDefinition);
      }
    }
  }

  public TypeDefinitionRegistry build() {
    TypeDefinitionRegistry registry = new TypeDefinitionRegistry();

    SchemaDefinition schemaDefinition = schemaCompositeDefinition.buildDefinition();
    if (schemaDefinition != null) {
      registry.add(schemaDefinition);
    }
    for (SchemaExtensionDefinition extension : schemaCompositeDefinition.getSourceExtensions()) {
      registry.add(extension);
    }

    for (GraphQLCompositeDefinition<?> builder : namedCompositeDefinitions.values()) {
      SDLDefinition<?> definition = builder.buildDefinition();
      if (definition != null) {
        registry.add(definition);
      }
      if (builder instanceof GraphQLExtendableCompositeDefinition<?, ?> extendableBuilder) {
        for (SDLDefinition<?> extension : extendableBuilder.getSourceExtensions()) {
          registry.add(extension);
        }
      }
    }

    for (GraphQLException additionalError : validate()) {
      registry.addError(additionalError);
    }

    return registry;
  }

  private List<GraphQLException> validate() {
    List<GraphQLException> errors = new ArrayList<>();

    List<SchemaDefinition> sourceSchemaDefinitions = schemaCompositeDefinition.getSourceDefinitions();
    if (sourceSchemaDefinitions.size() > 1) {
      for (SchemaDefinition schemaDefinition : sourceSchemaDefinitions.subList(1, sourceSchemaDefinitions.size())) {
        errors.add(new SchemaRedefinitionError(schemaDefinition));
      }
    }

    List<GraphQLError> operationRedefinitionErrors = new ArrayList<>();
    Map<String, OperationTypeDefinition> operationDefs = new LinkedHashMap<>();
    for (SchemaDefinition sourceSchemaDefinition : sourceSchemaDefinitions) {
      // pass an empty list because extensions are validated in a separate extensions validator
      SchemaExtensionsChecker.gatherOperationDefs(
        operationDefs,
        operationRedefinitionErrors,
        sourceSchemaDefinition,
        Collections.emptyList()
      );
    }
    if (!operationRedefinitionErrors.isEmpty()) {
      errors.add(new SchemaProblem(operationRedefinitionErrors));
    }

    for (GraphQLCompositeDefinition<?> compositeDefinition : namedCompositeDefinitions.values()) {
      if (compositeDefinition instanceof GraphQLDirectiveTypeCompositeDefinition directiveCompositeDefinition) {
        List<DirectiveDefinition> sourceDefinitions = directiveCompositeDefinition.getSourceDefinitions();
        if (sourceDefinitions.size() > 1) {
          DirectiveDefinition initialDefinition = sourceDefinitions.get(0);
          for (int i = 1; i < sourceDefinitions.size(); i++) {
            errors.add(new DirectiveRedefinitionError(sourceDefinitions.get(i), initialDefinition));
          }
        }
        continue;
      }

      List<TypeDefinition<?>> sourceDefinitions = new ArrayList<>();
      for (SDLDefinition<?> sourceDefinition : compositeDefinition.getSourceDefinitions()) {
        if (sourceDefinition instanceof TypeDefinition<?> typeDefinition) {
          sourceDefinitions.add(typeDefinition);
        }
      }
      if (sourceDefinitions.size() > 1) {
        TypeDefinition<?> initialDefinition = sourceDefinitions.get(0);
        for (int i = 1; i < sourceDefinitions.size(); i++) {
          errors.add(new TypeRedefinitionError(sourceDefinitions.get(i), initialDefinition));
        }
      }
    }

    return errors;
  }

  private static GraphQLCompositeDefinition<?> createCompositeDefinition(SDLDefinition<?> definition) {
    if (definition instanceof InputObjectTypeDefinition) return new GraphQLInputObjectTypeCompositeDefinition();
    if (definition instanceof ObjectTypeDefinition) return new GraphQLObjectTypeCompositeDefinition();
    if (definition instanceof InterfaceTypeDefinition) return new GraphQLInterfaceTypeCompositeDefinition();
    if (definition instanceof UnionTypeDefinition) return new GraphQLUnionTypeCompositeDefinition();
    if (definition instanceof EnumTypeDefinition) return new GraphQLEnumTypeCompositeDefinition();
    if (definition instanceof ScalarTypeDefinition) return new GraphQLScalarTypeCompositeDefinition();
    if (definition instanceof DirectiveDefinition) return new GraphQLDirectiveTypeCompositeDefinition();
    if (definition instanceof SchemaDefinition) return new GraphQLSchemaTypeCompositeDefinition();
    throw new IllegalStateException("Unknown definition type: " + definition.getClass().getName());
  }
}
