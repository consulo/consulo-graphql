/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.schema;

import com.google.common.collect.Lists;
import com.intellij.lang.jsgraphql.ide.validation.GraphQLErrorFilter;
import com.intellij.lang.jsgraphql.types.GraphQLError;
import com.intellij.lang.jsgraphql.types.GraphQLException;
import com.intellij.lang.jsgraphql.types.schema.GraphQLSchema;
import com.intellij.lang.jsgraphql.types.schema.idl.TypeDefinitionRegistry;
import com.intellij.lang.jsgraphql.types.schema.idl.errors.SchemaProblem;
import com.intellij.lang.jsgraphql.types.schema.validation.InvalidSchemaException;
import consulo.application.Application;
import consulo.application.ReadAction;
import consulo.component.extension.ExtensionPoint;
import consulo.project.Project;

import java.util.ArrayList;
import java.util.List;

public final class GraphQLSchemaInfo {
  private final GraphQLSchema schema;
  private final List<GraphQLException> additionalErrors;
  private final GraphQLRegistryInfo registryInfo;

  public GraphQLSchemaInfo(GraphQLSchema schema, List<GraphQLException> additionalErrors, GraphQLRegistryInfo registryInfo) {
    this.schema = schema;
    this.additionalErrors = additionalErrors;
    this.registryInfo = registryInfo;
  }

  public GraphQLSchema getSchema() {
    return schema;
  }

  public TypeDefinitionRegistry getRegistry() {
    return registryInfo.getTypeDefinitionRegistry();
  }

  public boolean isTooComplex() {
    return registryInfo.isTooComplex();
  }

  public List<GraphQLError> getErrors(Project project) {
    List<GraphQLException> rawErrors = Lists.newArrayList(additionalErrors);
    rawErrors.addAll(registryInfo.getErrors());
    rawErrors.addAll(schema.getErrors());

    List<GraphQLError> errors = new ArrayList<>();

    for (GraphQLException exception : rawErrors) {
      if (exception instanceof SchemaProblem schemaProblem) {
        errors.addAll(schemaProblem.getErrors());
      }
      else if (exception instanceof GraphQLError graphQLError) {
        errors.add(graphQLError);
      }
      else if (exception instanceof InvalidSchemaException invalidSchemaException) {
        errors.addAll(invalidSchemaException.getErrors());
      }
      else {
        errors.add(new GraphQLUnexpectedSchemaError(exception));
      }
    }

    return ReadAction.compute(() -> {
      ExtensionPoint<GraphQLErrorFilter> filters = Application.get().getExtensionPoint(GraphQLErrorFilter.class);
      List<GraphQLError> result = new ArrayList<>();
      for (GraphQLError error : errors) {
        if (filters.noneMatchSafe(filter -> filter.isGraphQLErrorSuppressed(project, error,
                                                                             GraphQLTypeDefinitionUtil.findElement(error, project)))) {
          result.add(error);
        }
      }
      return result;
    });
  }
}
