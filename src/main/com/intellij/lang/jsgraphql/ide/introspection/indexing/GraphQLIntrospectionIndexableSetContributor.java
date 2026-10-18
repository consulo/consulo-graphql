package com.intellij.lang.jsgraphql.ide.introspection.indexing;

import com.intellij.lang.jsgraphql.ide.introspection.remote.GraphQLRemoteSchemasRegistry;
import com.intellij.lang.jsgraphql.ide.introspection.source.GraphQLGeneratedSourcesManager;
import consulo.annotation.component.ExtensionImpl;
import consulo.language.psi.stub.IndexableSetContributor;
import consulo.virtualFileSystem.NewVirtualFileSystem;
import consulo.virtualFileSystem.StandardFileSystems;
import consulo.virtualFileSystem.VirtualFile;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@ExtensionImpl
public class GraphQLIntrospectionIndexableSetContributor extends IndexableSetContributor {
  @Override
  public Set<VirtualFile> getAdditionalRootsToIndex() {
    Set<VirtualFile> roots = new LinkedHashSet<>();
    List<String> paths = List.of(
      GraphQLGeneratedSourcesManager.getGeneratedSdlDirPath(),
      GraphQLRemoteSchemasRegistry.getRemoteSchemasDirPath()
    );
    for (String path : paths) {
      VirtualFile root = StandardFileSystems.local() instanceof NewVirtualFileSystem fileSystem
        ? fileSystem.findFileByPathIfCached(path)
        : null;
      if (root != null && root.isValid()) {
        roots.add(root);
      }
    }
    return roots;
  }
}
