package com.intellij.lang.jsgraphql.ide.config.scope;

import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigProvider;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLProjectConfig;
import consulo.application.util.CachedValue;
import consulo.language.psi.PsiFile;
import consulo.language.psi.PsiManager;
import consulo.language.psi.PsiModificationTracker;
import consulo.language.psi.scope.DelegatingGlobalSearchScope;
import consulo.language.psi.scope.GlobalSearchScope;
import consulo.project.Project;
import consulo.virtualFileSystem.VirtualFile;

public class GraphQLConfigScope extends DelegatingGlobalSearchScope {
  private final GraphQLProjectConfig projectConfig;

  private final PsiManager psiManager;
  private final GraphQLConfigProvider configProvider;

  private final CachedValue<GraphQLFileMatcherCache> matchingFiles;

  public GraphQLConfigScope(Project project, GlobalSearchScope baseScope, GraphQLProjectConfig projectConfig) {
    super(baseScope, projectConfig);
    this.projectConfig = projectConfig;

    psiManager = PsiManager.getInstance(project);
    configProvider = GraphQLConfigProvider.getInstance(project);

    matchingFiles = GraphQLFileMatcherCache.newInstance(project, PsiModificationTracker.MODIFICATION_COUNT);
  }

  protected GraphQLProjectConfig getProjectConfig() {
    return projectConfig;
  }

  @Override
  public final boolean contains(VirtualFile file) {
    if (!super.contains(file)) {
      return false;
    }

    return matchingFiles.getValue().match(file, this::match);
  }

  protected boolean match(VirtualFile file) {
    PsiFile psiFile = psiManager.findFile(file);
    if (psiFile == null) return false;
    if (projectConfig.isIncludedOutOfScopeFile(file)) {
      return true;
    }

    GraphQLProjectConfig matchingConfig = configProvider.resolveProjectConfig(psiFile);
    if (matchingConfig == null) {
      return projectConfig.isInProjectLibrary(file);
    }

    if (projectConfig.equals(matchingConfig)) {
      return true;
    }
    // ensure that matched the same config file, even if it matched another project in that config, e.g. a fallback
    if (!projectConfig.getRootConfig().equals(matchingConfig.getRootConfig())) {
      return false;
    }
    // a resolved config could be just a first one matching or even a fallback,
    // so to support shared files between projects we need to match them manually
    if (projectConfig.getRootConfig().requiresSchemaStrictMatch(file)) {
      return projectConfig.matchesSchema(psiFile);
    }
    else {
      return projectConfig.matches(psiFile);
    }
  }
}
