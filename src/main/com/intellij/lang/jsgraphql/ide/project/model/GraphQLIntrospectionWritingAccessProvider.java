package com.intellij.lang.jsgraphql.ide.project.model;

import com.intellij.lang.jsgraphql.ide.introspection.remote.GraphQLRemoteSchemasRegistry;
import com.intellij.lang.jsgraphql.ide.introspection.source.GraphQLGeneratedSourcesManager;
import consulo.annotation.component.ExtensionImpl;
import consulo.project.Project;
import consulo.virtualFileSystem.VirtualFile;
import consulo.virtualFileSystem.WritingAccessProvider;
import jakarta.inject.Inject;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

@ExtensionImpl
public class GraphQLIntrospectionWritingAccessProvider extends WritingAccessProvider {

  private final GraphQLGeneratedSourcesManager generatedSourcesManager;
  private final GraphQLRemoteSchemasRegistry remoteSchemasRegistry;

  @Inject
  public GraphQLIntrospectionWritingAccessProvider(Project project) {
    generatedSourcesManager = GraphQLGeneratedSourcesManager.getInstance(project);
    remoteSchemasRegistry = GraphQLRemoteSchemasRegistry.getInstance(project);
  }

  @Override
  public Collection<VirtualFile> requestWriting(VirtualFile... files) {
    List<VirtualFile> result = new ArrayList<>();
    for (VirtualFile file : files) {
      if (generatedSourcesManager.isGeneratedFile(file) || remoteSchemasRegistry.isRemoteSchemaFile(file)) {
        result.add(file);
      }
    }
    return result;
  }

  @Override
  public boolean isPotentiallyWritable(VirtualFile file) {
    return !generatedSourcesManager.isGeneratedFile(file) && !remoteSchemasRegistry.isRemoteSchemaFile(file);
  }
}
