/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.schema;

import com.intellij.lang.jsgraphql.types.GraphQLException;
import com.intellij.lang.jsgraphql.types.schema.idl.TypeDefinitionRegistry;

import java.util.List;

public final class GraphQLRegistryInfo {
  private final TypeDefinitionRegistry typeDefinitionRegistry;
  private final boolean isTooComplex;

  public GraphQLRegistryInfo(TypeDefinitionRegistry typeDefinitionRegistry) {
    this(typeDefinitionRegistry, false);
  }

  public GraphQLRegistryInfo(TypeDefinitionRegistry typeDefinitionRegistry, boolean isTooComplex) {
    this.typeDefinitionRegistry = typeDefinitionRegistry;
    this.isTooComplex = isTooComplex;
  }

  public TypeDefinitionRegistry getTypeDefinitionRegistry() {
    return typeDefinitionRegistry;
  }

  public boolean isTooComplex() {
    return isTooComplex;
  }

  public List<GraphQLException> getErrors() {
    return typeDefinitionRegistry.getErrors();
  }
}
