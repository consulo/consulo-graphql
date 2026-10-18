/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 *
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.project;

import consulo.annotation.component.ExtensionImpl;
import consulo.project.ui.view.tree.ProjectViewNestingRulesProvider;

/**
 * Nests GraphQL files created using introspection under their source JSON files.
 */
@ExtensionImpl
public final class GraphQLIntrospectionProjectViewNestingRulesProvider implements ProjectViewNestingRulesProvider {

  @Override
  public void addFileNestingRules(Consumer consumer) {
    consumer.addNestingRule(".json", ".json.graphql");
  }
}
