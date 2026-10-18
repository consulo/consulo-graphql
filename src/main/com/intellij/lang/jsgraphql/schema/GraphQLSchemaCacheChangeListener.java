/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.schema;

import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.TopicAPI;
import consulo.annotation.component.TopicBroadcastDirection;

/**
 * Some schema computation has finished in the background. Use {@link GraphQLSchemaProvider#getCachedSchemaInfo}
 * to retrieve the latest version without the need to wait for a computation to finish.
 */
@TopicAPI(value = ComponentScope.PROJECT, direction = TopicBroadcastDirection.NONE)
public interface GraphQLSchemaCacheChangeListener {
  /**
   * One or more GraphQL schema computations have finished and been put into the cache within {@link GraphQLSchemaProvider}.
   */
  void onSchemaCacheChanged();
}
