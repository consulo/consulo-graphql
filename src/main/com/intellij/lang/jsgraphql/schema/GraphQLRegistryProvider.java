/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.schema;

import com.intellij.lang.jsgraphql.ide.resolve.GraphQLScopeProvider;
import consulo.annotation.DeprecationInfo;
import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ServiceAPI;
import consulo.annotation.component.ServiceImpl;
import consulo.language.psi.PsiElement;
import consulo.language.psi.scope.GlobalSearchScope;
import consulo.project.Project;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.jspecify.annotations.Nullable;

@Deprecated
@DeprecationInfo("Use GraphQLSchemaProvider instead")
@ServiceAPI(ComponentScope.PROJECT)
@ServiceImpl
@Singleton
public final class GraphQLRegistryProvider {
  private final Project project;

  @Inject
  public GraphQLRegistryProvider(Project project) {
    this.project = project;
  }

  public static GraphQLRegistryProvider getInstance(Project project) {
    return project.getInstance(GraphQLRegistryProvider.class);
  }

  @Deprecated
  @DeprecationInfo("Use GraphQLSchemaProvider instead")
  public GraphQLRegistryInfo getRegistryInfo(@Nullable PsiElement context) {
    GlobalSearchScope schemaScope = GraphQLScopeProvider.getInstance(project).getResolveScope(context, true);
    GraphQLSchemaInfo schemaInfo = GraphQLSchemaProvider.getInstance(project).getSchemaInfo(schemaScope);
    return new GraphQLRegistryInfo(schemaInfo.getRegistry(), schemaInfo.isTooComplex());
  }
}
