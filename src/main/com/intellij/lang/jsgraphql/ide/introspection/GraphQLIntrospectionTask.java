/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 *
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.introspection;

import com.intellij.lang.jsgraphql.ide.config.model.GraphQLConfigEndpoint;
import consulo.project.Project;

/**
 * Represents an executable introspection query against a GraphQL endpoint
 */
public final class GraphQLIntrospectionTask implements Runnable {

  private final Project myProject;
  private final GraphQLConfigEndpoint myEndpoint;

  public GraphQLIntrospectionTask(Project project, GraphQLConfigEndpoint endpoint) {
    myProject = project;
    myEndpoint = endpoint;
  }

  public GraphQLConfigEndpoint getEndpoint() {
    return myEndpoint;
  }

  @Override
  public void run() {
    GraphQLIntrospectionService.getInstance(myProject).performIntrospectionQuery(myEndpoint);
  }
}
