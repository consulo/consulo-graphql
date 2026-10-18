package com.intellij.lang.jsgraphql.ide.resolve;

import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigProvider;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLProjectConfig;
import com.intellij.lang.jsgraphql.ide.resolve.scope.GraphQLModuleLibrariesScope;
import com.intellij.lang.jsgraphql.ide.resolve.scope.GraphQLRestrictedFileTypesScope;
import com.intellij.lang.jsgraphql.psi.GraphQLFragmentDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLFragmentSpread;
import com.intellij.lang.jsgraphql.psi.GraphQLIdentifier;
import com.intellij.lang.jsgraphql.schema.library.GraphQLLibraryManager;
import consulo.annotation.access.RequiredReadAction;
import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ServiceAPI;
import consulo.annotation.component.ServiceImpl;
import consulo.application.util.CachedValue;
import consulo.application.util.CachedValueProvider;
import consulo.application.util.CachedValuesManager;
import consulo.application.util.registry.Registry;
import consulo.application.util.registry.RegistryValue;
import consulo.application.util.registry.RegistryValueListener;
import consulo.disposer.Disposable;
import consulo.language.editor.scratch.ScratchUtil;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFile;
import consulo.language.psi.scope.GlobalSearchScope;
import consulo.language.psi.util.LanguageCachedValueUtil;
import consulo.project.Project;
import consulo.util.dataholder.Key;
import consulo.virtualFileSystem.VirtualFile;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.jspecify.annotations.Nullable;

@ServiceAPI(ComponentScope.PROJECT)
@ServiceImpl
@Singleton
public final class GraphQLScopeProvider implements Disposable {
  private static final Key<CachedValue<GlobalSearchScope>> NON_STRICT_SCOPE_KEY = Key.create("graphql.non.strict.scope");
  private static final Key<CachedValue<GlobalSearchScope>> STRICT_SCOPE_KEY = Key.create("graphql.strict.scope");

  private final Project project;

  private final CachedValue<GlobalSearchScope> globalScopeCache;

  @Inject
  public GraphQLScopeProvider(Project project) {
    this.project = project;

    Registry.get(GraphQLModuleLibrariesScope.REGISTRY_KEY).addListener(new RegistryValueListener() {
      @Override
      public void afterValueChanged(RegistryValue value) {
        GraphQLScopeDependency.getInstance(project).update();
      }
    }, this);

    globalScopeCache = CachedValuesManager.getManager(project).createCachedValue(
      () -> CachedValueProvider.Result.create(
        createScope(project, GlobalSearchScope.projectScope(project)),
        GraphQLScopeDependency.getInstance(project)
      )
    );
  }

  public GlobalSearchScope getGlobalScope() {
    return globalScopeCache.getValue();
  }

  @RequiredReadAction
  public GlobalSearchScope getResolveScope(@Nullable PsiElement element) {
    return getResolveScope(element, !isResolvedInNonStrictScope(element));
  }

  @RequiredReadAction
  public GlobalSearchScope getResolveScope(@Nullable PsiElement element, boolean isStrict) {
    if (element == null || !GraphQLConfigProvider.getInstance(project).isInitialized()) {
      return GlobalSearchScope.EMPTY_SCOPE;
    }

    return isStrict
           ? getOrCreateScope(element, STRICT_SCOPE_KEY)
           : getOrCreateScope(element, NON_STRICT_SCOPE_KEY);
  }

  private GlobalSearchScope getOrCreateScope(PsiElement element, Key<CachedValue<GlobalSearchScope>> key) {
    PsiFile file = element.getContainingFile().getOriginalFile();

    return LanguageCachedValueUtil.getCachedValue(file, key, () -> {
      GraphQLConfigProvider configProvider = GraphQLConfigProvider.getInstance(project);
      GraphQLProjectConfig projectConfig = configProvider.resolveProjectConfig(file);
      GlobalSearchScope scope;
      if (projectConfig != null) {
        scope = key == STRICT_SCOPE_KEY ? projectConfig.getSchemaScope() : projectConfig.getScope();
      }
      else if (!configProvider.getHasExplicitConfiguration() || GraphQLGlobalResolveFilter.isGlobalResolveForcedFor(file)) {
        scope = getGlobalScope();
      }
      else {
        scope = createScope(project, GlobalSearchScope.fileScope(file));
      }

      if (ScratchUtil.isScratch(file.getVirtualFile())) {
        scope = scope.union(GlobalSearchScope.fileScope(file));
      }

      return CachedValueProvider.Result.create(scope, file, GraphQLScopeDependency.getInstance(project));
    });
  }

  @Override
  public void dispose() {
  }

  public static GraphQLScopeProvider getInstance(Project project) {
    return project.getInstance(GraphQLScopeProvider.class);
  }

  public static GlobalSearchScope createScope(Project project, GlobalSearchScope baseScope) {
    return createScope(project, baseScope, null);
  }

  public static GlobalSearchScope createScope(Project project, GlobalSearchScope baseScope, @Nullable VirtualFile file) {
    GlobalSearchScope scope = GlobalSearchScope.union(new GlobalSearchScope[]{
      baseScope,
      GraphQLLibraryManager.getInstance(project).createGlobalScope(project)
    });

    if (GraphQLModuleLibrariesScope.isEnabled()) {
      scope = scope.union(GraphQLModuleLibrariesScope.create(project, file));
    }

    return new GraphQLRestrictedFileTypesScope(scope);
  }

  public static boolean isResolvedInNonStrictScope(@Nullable PsiElement element) {
    PsiElement context = element instanceof GraphQLIdentifier ? element.getParent() : element;
    return context instanceof GraphQLFragmentSpread || context instanceof GraphQLFragmentDefinition;
  }
}
