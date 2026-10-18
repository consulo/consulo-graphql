package com.intellij.lang.jsgraphql.ide.resolve.scope;

import consulo.application.util.registry.Registry;
import consulo.language.psi.scope.DelegatingGlobalSearchScope;
import consulo.language.psi.scope.GlobalSearchScope;
import consulo.module.Module;
import consulo.module.content.ProjectFileIndex;
import consulo.module.content.ProjectRootManager;
import consulo.module.content.layer.orderEntry.LibraryOrderEntry;
import consulo.module.content.layer.orderEntry.OrderEntry;
import consulo.project.Project;
import consulo.project.content.scope.ProjectScopes;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

public final class GraphQLModuleLibrariesScope extends DelegatingGlobalSearchScope {
  public static final String REGISTRY_KEY = "graphql.config.scope.module.libraries";

  private final ProjectFileIndex fileIndex;

  private GraphQLModuleLibrariesScope(Project project, GlobalSearchScope baseScope) {
    super(baseScope);
    fileIndex = ProjectRootManager.getInstance(project).getFileIndex();
  }

  @Override
  public boolean contains(VirtualFile file) {
    if (!super.contains(file)) {
      return false;
    }
    for (OrderEntry entry : fileIndex.getOrderEntriesForFile(file)) {
      if (entry instanceof LibraryOrderEntry) {
        return true;
      }
    }
    return false;
  }

  public static boolean isEnabled() {
    return Registry.is(REGISTRY_KEY, true);
  }

  public static GlobalSearchScope create(Project project, @Nullable VirtualFile file) {
    GlobalSearchScope librariesScope = (GlobalSearchScope)ProjectScopes.getLibrariesScope(project);
    Module module = file != null ? ProjectRootManager.getInstance(project).getFileIndex().getModuleForFile(file) : null;
    GlobalSearchScope baseScope = module != null
                                  ? GlobalSearchScope.moduleRuntimeScope(module, false).intersectWith(librariesScope)
                                  : librariesScope;
    return new GraphQLModuleLibrariesScope(project, baseScope);
  }
}
