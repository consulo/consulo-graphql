package com.intellij.lang.jsgraphql.schema.library;

import consulo.annotation.component.ExtensionImpl;
import consulo.language.psi.stub.IndexableSetContributor;
import consulo.project.Project;
import consulo.virtualFileSystem.VirtualFile;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

@ExtensionImpl
public final class GraphQLLibraryIndexContributor extends IndexableSetContributor {
  @Override
  public Set<VirtualFile> getAdditionalProjectRootsToIndex(Project project) {
    if (project.isDefault() || project.isDisposed()) {
      return Collections.emptySet();
    }
    Set<VirtualFile> roots = new LinkedHashSet<>(GraphQLLibraryManager.getInstance(project).getAttachedLibraryRoots());
    roots.removeAll(GraphQLLibraryManager.getBundledLibraryFiles().values());
    return roots;
  }

  @Override
  public Set<VirtualFile> getAdditionalRootsToIndex() {
    return new LinkedHashSet<>(GraphQLLibraryManager.getBundledLibraryFiles().values());
  }
}
