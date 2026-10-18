/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.schema;

import com.intellij.lang.jsgraphql.psi.GraphQLFragmentDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLIdentifier;
import com.intellij.lang.jsgraphql.psi.GraphQLListType;
import com.intellij.lang.jsgraphql.psi.GraphQLNonNullType;
import com.intellij.lang.jsgraphql.psi.GraphQLTypeCondition;
import com.intellij.lang.jsgraphql.psi.GraphQLTypeName;
import com.intellij.lang.jsgraphql.psi.GraphQLTypeOwner;
import com.intellij.lang.jsgraphql.types.language.ArrayValue;
import com.intellij.lang.jsgraphql.types.language.BooleanValue;
import com.intellij.lang.jsgraphql.types.language.EnumValue;
import com.intellij.lang.jsgraphql.types.language.FloatValue;
import com.intellij.lang.jsgraphql.types.language.IntValue;
import com.intellij.lang.jsgraphql.types.language.InterfaceTypeDefinition;
import com.intellij.lang.jsgraphql.types.language.NullValue;
import com.intellij.lang.jsgraphql.types.language.ObjectTypeDefinition;
import com.intellij.lang.jsgraphql.types.language.ObjectValue;
import com.intellij.lang.jsgraphql.types.language.StringValue;
import com.intellij.lang.jsgraphql.types.language.VariableReference;
import com.intellij.lang.jsgraphql.types.schema.GraphQLArgument;
import com.intellij.lang.jsgraphql.types.schema.GraphQLFieldDefinition;
import com.intellij.lang.jsgraphql.types.schema.GraphQLInterfaceType;
import com.intellij.lang.jsgraphql.types.schema.GraphQLList;
import com.intellij.lang.jsgraphql.types.schema.GraphQLModifiedType;
import com.intellij.lang.jsgraphql.types.schema.GraphQLNamedOutputType;
import com.intellij.lang.jsgraphql.types.schema.GraphQLNonNull;
import com.intellij.lang.jsgraphql.types.schema.GraphQLObjectType;
import com.intellij.lang.jsgraphql.types.schema.GraphQLSchema;
import com.intellij.lang.jsgraphql.types.schema.GraphQLType;
import com.intellij.lang.jsgraphql.types.schema.GraphQLTypeUtil;
import com.intellij.lang.jsgraphql.types.schema.GraphQLUnionType;
import com.intellij.lang.jsgraphql.types.schema.GraphQLUnmodifiedType;
import com.intellij.lang.jsgraphql.types.schema.idl.TypeDefinitionRegistry;
import consulo.language.psi.PsiElement;
import consulo.language.psi.util.PsiTreeUtil;
import consulo.logging.Logger;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public final class GraphQLSchemaUtil {
  private static final Logger LOG = Logger.getInstance(GraphQLSchemaUtil.class);

  private GraphQLSchemaUtil() {
  }

  /**
   * Provides the IDL string version of a type including handling of types wrapped in non-null/list-types
   */
  public static String formatAsTypeReference(@Nullable GraphQLType rawType) {
    if (rawType == null) {
      return "";
    }

    StringBuilder sb = new StringBuilder();
    ArrayDeque<String> stack = new ArrayDeque<>();

    GraphQLType type = rawType;
    while (true) {
      if (type instanceof GraphQLNonNull nonNull) {
        type = nonNull.getWrappedType();
        stack.add("!");
      }
      else if (type instanceof GraphQLList list) {
        type = list.getWrappedType();
        sb.append("[");
        stack.add("]");
      }
      else if (type instanceof GraphQLUnmodifiedType unmodifiedType) {
        sb.append(unmodifiedType.getName());
        break;
      }
      else {
        LOG.error("Unknown type: " + type);
        break;
      }
    }

    while (!stack.isEmpty()) {
      sb.append(stack.removeLast());
    }

    return sb.toString();
  }

  public static @Nullable String getTypeDescription(@Nullable GraphQLType type) {
    GraphQLUnmodifiedType unmodifiedType = type != null ? getUnmodified(type) : null;
    return unmodifiedType != null ? unmodifiedType.getDescription() : null;
  }

  public static String getTypeName(@Nullable GraphQLType type) {
    GraphQLUnmodifiedType unmodifiedType = type != null ? getUnmodified(type) : null;
    String name = unmodifiedType != null ? unmodifiedType.getName() : null;
    return name != null ? name : "";
  }

  /**
   * Gets the unmodified type by unwrapping all modifier types (non-null/list).
   * Returns the base unmodified type or null if the input is null or not an unmodified type.
   *
   * @return the unmodified base type, or null if not found
   */
  public static @Nullable GraphQLUnmodifiedType getUnmodified(GraphQLType receiver) {
    return unwrapType(receiver);
  }

  private static @Nullable GraphQLUnmodifiedType unwrapType(@Nullable GraphQLType type) {
    if (type instanceof GraphQLModifiedType modifiedType) {
      return unwrapType(modifiedType.getWrappedType());
    }
    return type instanceof GraphQLUnmodifiedType unmodifiedType ? unmodifiedType : null;
  }

  public static @Nullable GraphQLType unwrapListType(@Nullable GraphQLType rawType) {
    GraphQLType type = rawType;
    while (GraphQLTypeUtil.isWrapped(type)) {
      if (GraphQLTypeUtil.isList(type)) {
        return GraphQLTypeUtil.unwrapOne(type);
      }
      type = GraphQLTypeUtil.unwrapOne(type);
    }
    return type;
  }

  public static String getValueTypeName(Object value) {
    if (value instanceof IntValue) return "Int";
    if (value instanceof FloatValue) return "Float";
    if (value instanceof StringValue) return "String";
    if (value instanceof EnumValue) return "Enum";
    if (value instanceof BooleanValue) return "Boolean";
    if (value instanceof NullValue) return "null";
    if (value instanceof ArrayValue) return "Array";
    if (value instanceof ObjectValue) return "Object";
    if (value instanceof VariableReference) return "Reference";
    return value.getClass().getSimpleName();
  }

  public static Set<String> getSchemaOperationTypeNames(GraphQLSchema schema) {
    GraphQLObjectType queryType = schema.getQueryType();
    GraphQLObjectType mutationType = schema.getMutationType();
    GraphQLObjectType subscriptionType = schema.getSubscriptionType();
    Set<String> names = new LinkedHashSet<>();
    names.add(queryType != null ? queryType.getName() : GraphQLKnownTypes.QUERY_TYPE);
    names.add(mutationType != null ? mutationType.getName() : GraphQLKnownTypes.MUTATION_TYPE);
    names.add(subscriptionType != null ? subscriptionType.getName() : GraphQLKnownTypes.SUBSCRIPTION_TYPE);
    return names;
  }

  public static boolean hasRequiredArgs(@Nullable GraphQLFieldDefinition field) {
    if (field == null) {
      return false;
    }

    boolean hasRequiredArgs = false;
    for (GraphQLArgument fieldArgument : field.getArguments()) {
      if (fieldArgument.getType() instanceof GraphQLNonNull) {
        hasRequiredArgs = true;
        break;
      }
    }
    return hasRequiredArgs;
  }

  /**
   * Gets whether the specified fragment candidate is valid to spread inside the specified required type scope
   *
   * @param typeDefinitionRegistry registry with available schema types, used to resolve union members and interface implementations
   * @param fragmentCandidate      the fragment to check for being able to validly spread under the required type scope
   * @param requiredTypeScope      the type scope in which the fragment is a candidate to spread
   * @return true if the fragment candidate is valid to be spread inside the type scope
   */
  public static boolean isFragmentApplicableInTypeScope(TypeDefinitionRegistry typeDefinitionRegistry,
                                                        GraphQLFragmentDefinition fragmentCandidate,
                                                        GraphQLType requiredTypeScope) {
    // unwrap non-nullable and list types
    GraphQLUnmodifiedType typeScope = unwrapType(requiredTypeScope);
    if (typeScope == null) {
      return false;
    }

    GraphQLTypeCondition typeCondition = fragmentCandidate.getTypeCondition();
    GraphQLTypeName typeName = typeCondition != null ? typeCondition.getTypeName() : null;
    if (typeName == null) {
      return false;
    }

    String fragmentTypeName = Objects.requireNonNullElse(typeName.getName(), "");
    if (fragmentTypeName.equals(getTypeName(typeScope))) {
      // direct match, e.g. User scope, fragment on User
      return true;
    }

    // check whether compatible based on interfaces and unions
    return isCompatibleFragment(typeDefinitionRegistry, typeScope, fragmentTypeName);
  }

  /**
   * Gets whether a fragment type condition name is compatible with the required type scope
   *
   * @param typeDefinitionRegistry registry with available schema types, used to resolve union members and interface implementations
   * @param rawRequiredTypeScope   the type scope in which the fragment is a candidate to spread
   * @param fragmentTypeName       the name of the type that a candidate fragment applies to
   * @return true if the candidate type condtion name is compatible inside the required type scope
   */
  private static boolean isCompatibleFragment(TypeDefinitionRegistry typeDefinitionRegistry,
                                              @Nullable GraphQLType rawRequiredTypeScope,
                                              @Nullable String fragmentTypeName) {
    GraphQLUnmodifiedType requiredTypeScope = unwrapType(rawRequiredTypeScope);

    if (requiredTypeScope instanceof GraphQLInterfaceType interfaceType) {
      // also include fragments on types implementing the interface scope
      if (typeDefinitionRegistry.types().get(interfaceType.getName()) instanceof InterfaceTypeDefinition typeScopeDefinition) {
        List<ObjectTypeDefinition> implementations = typeDefinitionRegistry.getImplementationsOf(typeScopeDefinition);
        for (ObjectTypeDefinition implementation : implementations) {
          if (Objects.equals(implementation.getName(), fragmentTypeName)) {
            return true;
          }
        }
      }
    }
    else if (requiredTypeScope instanceof GraphQLObjectType objectType) {
      // include fragments on the interfaces implemented by the object type
      for (GraphQLNamedOutputType outputType : objectType.getInterfaces()) {
        if (Objects.equals(outputType.getName(), fragmentTypeName)) {
          return true;
        }
      }
    }
    else if (requiredTypeScope instanceof GraphQLUnionType unionType) {
      for (GraphQLNamedOutputType outputType : unionType.getTypes()) {
        // check each type in the union for compatibility
        if (Objects.equals(outputType.getName(), fragmentTypeName) ||
            isCompatibleFragment(typeDefinitionRegistry, outputType, fragmentTypeName)) {
          return true;
        }
      }
    }
    return false;
  }

  public static @Nullable GraphQLType computeDeclaredType(GraphQLTypeOwner owner) {
    com.intellij.lang.jsgraphql.psi.GraphQLType psiType = owner.getType();
    if (psiType == null) {
      return null;
    }

    // TODO: implement in PSI properly
    GraphQLIdentifier typeIdentifier = PsiTreeUtil.findChildOfType(psiType, GraphQLIdentifier.class);
    if (typeIdentifier == null) {
      return null;
    }

    GraphQLSchema schema = GraphQLSchemaProvider.getInstance(owner.getProject()).getSchemaInfo(owner).getSchema();
    GraphQLType schemaType = schema.getType(typeIdentifier.getText());
    if (schemaType == null) {
      return null;
    }

    PsiElement parent = typeIdentifier;
    while (parent != null && parent != psiType) {
      if (parent instanceof GraphQLListType) {
        schemaType = new GraphQLList(schemaType);
      }
      else if (parent instanceof GraphQLNonNullType) {
        schemaType = new GraphQLNonNull(schemaType);
      }
      parent = parent.getParent();
    }
    return schemaType;
  }
}
