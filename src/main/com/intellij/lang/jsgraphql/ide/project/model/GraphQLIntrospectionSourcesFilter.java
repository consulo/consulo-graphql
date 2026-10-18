package com.intellij.lang.jsgraphql.ide.project.model;

import com.intellij.lang.jsgraphql.ide.introspection.remote.GraphQLRemoteSchemasRegistry;
import com.intellij.lang.jsgraphql.ide.introspection.source.GraphQLGeneratedSourcesManager;
import consulo.annotation.access.RequiredReadAction;
import consulo.annotation.component.ExtensionImpl;
import consulo.project.Project;
import consulo.project.content.GeneratedSourcesFilter;
import consulo.virtualFileSystem.VirtualFile;
import jakarta.inject.Inject;

@ExtensionImpl
public class GraphQLIntrospectionSourcesFilter implements GeneratedSourcesFilter {
  private final Project project;

  @Inject
  public GraphQLIntrospectionSourcesFilter(Project project) {
    this.project = project;
  }

  @RequiredReadAction
  @Override
  public boolean isGeneratedSource(VirtualFile file) {
    return GraphQLGeneratedSourcesManager.getInstance(project).isGeneratedFile(file) ||
           GraphQLRemoteSchemasRegistry.getInstance(project).isRemoteSchemaFile(file);
  }
}
