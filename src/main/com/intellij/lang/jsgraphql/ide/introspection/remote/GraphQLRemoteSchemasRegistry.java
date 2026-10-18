package com.intellij.lang.jsgraphql.ide.introspection.remote;

import com.intellij.lang.jsgraphql.GraphQLFileType;
import com.intellij.lang.jsgraphql.GraphQLUtil;
import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ServiceAPI;
import consulo.annotation.component.ServiceImpl;
import consulo.application.ReadAction;
import consulo.container.boot.ContainerPathManager;
import consulo.language.psi.scope.GlobalSearchScope;
import consulo.language.psi.scope.GlobalSearchScopesCore;
import consulo.project.Project;
import consulo.util.io.FileUtil;
import consulo.virtualFileSystem.StandardFileSystems;
import consulo.virtualFileSystem.VirtualFile;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@ServiceAPI(ComponentScope.PROJECT)
@ServiceImpl
@Singleton
public final class GraphQLRemoteSchemasRegistry {
  private static final String GRAPHQL_REMOTE_DIR = "remote";

  private final Project myProject;

  private final Map<String, String> myAssociations = new ConcurrentHashMap<>();

  @Inject
  public GraphQLRemoteSchemasRegistry(Project project) {
    myProject = project;
  }

  public static GraphQLRemoteSchemasRegistry getInstance(Project project) {
    return project.getInstance(GraphQLRemoteSchemasRegistry.class);
  }

  public static String getRemoteSchemasDirPath() {
    return FileUtil.join(ContainerPathManager.get().getConfigPath(), GraphQLUtil.GRAPHQL_CACHE_DIR_NAME, GRAPHQL_REMOTE_DIR);
  }

  private static boolean isInRemoteSchemasRoot(@Nullable VirtualFile file) {
    if (file == null || file.getFileType() != GraphQLFileType.INSTANCE) {
      return false;
    }
    VirtualFile parent = file.getParent();
    return parent != null &&
           parent.getName().equals(GRAPHQL_REMOTE_DIR) &&
           FileUtil.isAncestor(getRemoteSchemasDirPath(), file.getPath(), true);
  }

  public void associate(String filePath, String configPath) {
    myAssociations.put(FileUtil.toSystemIndependentName(filePath), FileUtil.toSystemIndependentName(configPath));
  }

  private @Nullable String getSourcePath(@Nullable VirtualFile file) {
    return file != null ? myAssociations.get(file.getPath()) : null;
  }

  public @Nullable String getSourcePath(String filePath) {
    return myAssociations.get(FileUtil.toSystemIndependentName(filePath));
  }

  public @Nullable VirtualFile getSourceFile(@Nullable VirtualFile file) {
    String sourcePath = getSourcePath(file);
    if (sourcePath == null) {
      return null;
    }
    return ReadAction.compute(() -> StandardFileSystems.local().findFileByPath(sourcePath));
  }

  public boolean isRemoteSchemaFile(@Nullable VirtualFile virtualFile) {
    if (getSourcePath(virtualFile) != null) {
      return true;
    }
    return isInRemoteSchemasRoot(virtualFile);
  }

  public GlobalSearchScope createRemoteIntrospectionScope() {
    VirtualFile dir = StandardFileSystems.local().findFileByPath(getRemoteSchemasDirPath());
    if (dir == null) {
      return GlobalSearchScope.EMPTY_SCOPE;
    }
    return GlobalSearchScopesCore.directoryScope(myProject, dir, false);
  }
}
