package com.intellij.lang.jsgraphql.ide.config;

import com.intellij.lang.jsgraphql.GraphQLConcurrencyUtil;
import com.intellij.lang.jsgraphql.GraphQLConfigOverridePath;
import com.intellij.lang.jsgraphql.GraphQLPluginDisposable;
import com.intellij.lang.jsgraphql.GraphQLUtil;
import com.intellij.lang.jsgraphql.ide.config.env.GraphQLConfigEnvironmentListener;
import com.intellij.lang.jsgraphql.ide.config.loader.GraphQLConfigLoader;
import com.intellij.lang.jsgraphql.ide.config.loader.GraphQLRawConfig;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLConfig;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLProjectConfig;
import com.intellij.lang.jsgraphql.ide.introspection.remote.GraphQLRemoteSchemasRegistry;
import com.intellij.lang.jsgraphql.ide.introspection.source.GraphQLGeneratedSourcesManager;
import com.intellij.lang.jsgraphql.ide.resolve.GraphQLResolveUtil;
import com.intellij.lang.jsgraphql.ide.resolve.GraphQLScopeDependency;
import com.intellij.lang.jsgraphql.psi.GraphQLFile;
import com.intellij.lang.jsgraphql.psi.GraphQLPsiUtil;
import consulo.annotation.access.RequiredReadAction;
import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ServiceAPI;
import consulo.annotation.component.ServiceImpl;
import consulo.application.Application;
import consulo.application.ReadAction;
import consulo.application.WriteAction;
import consulo.application.progress.ProgressManager;
import consulo.application.util.CachedValue;
import consulo.application.util.CachedValueProvider;
import consulo.application.util.CachedValuesManager;
import consulo.application.util.concurrent.AppExecutorUtil;
import consulo.component.ProcessCanceledException;
import consulo.component.messagebus.MessageBusConnection;
import consulo.component.util.ModificationTracker;
import consulo.component.util.SimpleModificationTracker;
import consulo.disposer.Disposable;
import consulo.document.Document;
import consulo.document.FileDocumentManager;
import consulo.language.editor.DaemonCodeAnalyzer;
import consulo.language.editor.scratch.ScratchUtil;
import consulo.language.psi.PsiComment;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFile;
import consulo.language.psi.PsiManager;
import consulo.language.psi.PsiWhiteSpace;
import consulo.language.psi.scope.GlobalSearchScope;
import consulo.language.psi.search.FilenameIndex;
import consulo.language.psi.util.LanguageCachedValueUtil;
import consulo.language.psi.util.PsiTreeUtil;
import consulo.logging.Logger;
import consulo.module.content.ProjectRootManager;
import consulo.module.content.layer.event.ModuleRootEvent;
import consulo.module.content.layer.event.ModuleRootListener;
import consulo.project.Project;
import consulo.util.concurrent.coroutine.Coroutine;
import consulo.util.concurrent.coroutine.CoroutineScope;
import consulo.util.concurrent.coroutine.step.CodeExecution;
import consulo.util.concurrent.coroutine.step.CompletableFutureStep;
import consulo.util.dataholder.Key;
import consulo.util.lang.ref.SimpleReference;
import consulo.virtualFileSystem.StandardFileSystems;
import consulo.virtualFileSystem.TempFileSystem;
import consulo.virtualFileSystem.VirtualFile;
import consulo.virtualFileSystem.VirtualFileManager;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

@ServiceAPI(ComponentScope.PROJECT)
@ServiceImpl
@Singleton
public final class GraphQLConfigProvider implements ModificationTracker, GraphQLConfigEnvironmentListener {
  private static final Logger LOG = Logger.getInstance(GraphQLConfigProvider.class);

  private static final Key<CachedValue<@Nullable GraphQLConfigSearchResult>> CONFIG_CLOSEST =
    Key.create("graphql.config.closest");
  private static final Key<CachedValue<@Nullable GraphQLConfigOverride>> CONFIG_OVERRIDE_FILE_KEY =
    Key.create("graphql.config.override.file");
  private static final Key<CachedValue<@Nullable GraphQLConfigOverridePath>> CONFIG_OVERRIDE_PATH_KEY =
    Key.create("graphql.config.override.path");

  private static final int CONFIG_RELOAD_DELAY = 500;

  public static GraphQLConfigProvider getInstance(Project project) {
    return project.getInstance(GraphQLConfigProvider.class);
  }

  private final Project project;

  private final GraphQLGeneratedSourcesManager generatedSourcesManager;
  private final GraphQLRemoteSchemasRegistry remoteSchemasRegistry;
  private final GraphQLScopeDependency scopeDependency;

  private final Object reloadLock = new Object();
  private @Nullable Future<?> reloadRequest;
  private CompletableFuture<?> reloadQueue = CompletableFuture.completedFuture(null);

  // need to trigger invalidation of dependent caches regardless of whether any changes are detected or not
  private final AtomicBoolean pendingInvalidation = new AtomicBoolean(false);

  private volatile boolean initialized = false;

  /**
   * Use this service as a dependency for tracking content changes in configuration files.
   * Note that calculations that depend on the scope structure should probably depend on
   * {@link GraphQLScopeDependency} instead, which tracks this service state and some more stuff,
   * which could affect resolve and type evaluation.
   */
  private final SimpleModificationTracker modificationTracker = new SimpleModificationTracker();

  private final Map<VirtualFile, ConfigEntry> configData = new ConcurrentHashMap<>();

  // NB: this is directory -> config mapping, because a physical config file may not exist
  private final AtomicReference<Map<VirtualFile, GraphQLConfig>> contributedConfigs = new AtomicReference<>(Collections.emptyMap());

  private final CachedValue<Set<VirtualFile>> configFiles;

  private final CachedValue<ConcurrentMap<VirtualFile, Optional<VirtualFile>>> configFileInDirectory;

  private final CachedValue<ConcurrentMap<VirtualFile, Optional<GraphQLConfig>>> configsInParentDirectories;

  @Inject
  public GraphQLConfigProvider(Project project) {
    this.project = project;
    generatedSourcesManager = GraphQLGeneratedSourcesManager.getInstance(project);
    remoteSchemasRegistry = GraphQLRemoteSchemasRegistry.getInstance(project);
    scopeDependency = GraphQLScopeDependency.getInstance(project);

    CachedValuesManager cachedValuesManager = CachedValuesManager.getManager(project);
    configFiles = cachedValuesManager.createCachedValue(() -> CachedValueProvider.Result.create(
      queryAllConfigFiles(),
      VirtualFileManager.VFS_STRUCTURE_MODIFICATIONS,
      ProjectRootManager.getInstance(project)
    ));
    configFileInDirectory = cachedValuesManager.createCachedValue(
      () -> CachedValueProvider.Result.create(new ConcurrentHashMap<>(), scopeDependency)
    );
    configsInParentDirectories = cachedValuesManager.createCachedValue(
      () -> CachedValueProvider.Result.create(new ConcurrentHashMap<>(), scopeDependency)
    );

    Disposable disposable = GraphQLPluginDisposable.getInstance(project);
    MessageBusConnection connection = project.getMessageBus().connect(disposable);
    connection.subscribe(GraphQLConfigEnvironmentListener.class, this);
    connection.subscribe(ModuleRootListener.class, new ModuleRootListener() {
      @Override
      public void rootsChanged(ModuleRootEvent event) {
        scheduleConfigurationReload();
      }
    });

    VirtualFileManager.getInstance().addAsyncFileListener(new GraphQLConfigFileListener(project), disposable);
  }

  @RequiredReadAction
  public @Nullable GraphQLProjectConfig resolveProjectConfig(PsiFile context) {
    // shouldn't try resolving for the config file itself
    if (GraphQLConfigUtil.isConfigFile(context)) {
      return null;
    }

    GraphQLConfigSearchResult searchResult = findConfig(context);
    if (searchResult == null) {
      return null;
    }
    if (searchResult.getProjectName() != null) {
      return searchResult.getConfig().findProject(searchResult.getProjectName());
    }
    return searchResult.getConfig().match(context);
  }

  @RequiredReadAction
  public @Nullable GraphQLProjectConfig resolveProjectConfig(VirtualFile virtualFile) {
    PsiFile psiFile = PsiManager.getInstance(project).findFile(virtualFile);
    return psiFile != null ? resolveProjectConfig(psiFile) : null;
  }

  public @Nullable GraphQLConfig getForConfigFile(@Nullable VirtualFile file) {
    if (file == null) {
      return null;
    }
    if (file.isDirectory()) {
      return contributedConfigs.get().get(file);
    }
    ConfigEntry entry = configData.get(file);
    return entry != null ? entry.config : null;
  }

  public boolean isCachedConfigOutdated(@Nullable VirtualFile file) {
    if (file == null) return false;
    ConfigEntry entry = configData.get(file);
    if (entry == null) return false;
    return ReadAction.compute(() -> file.getTimeStamp() != entry.timeStamp || FileDocumentManager.getInstance().isFileModified(file));
  }

  public List<GraphQLConfig> getAllConfigs() {
    return getAllConfigs(true);
  }

  public List<GraphQLConfig> getAllConfigs(boolean includeContributed) {
    List<GraphQLConfig> configs = new ArrayList<>();
    for (ConfigEntry entry : configData.values()) {
      if (entry.config != null) {
        configs.add(entry.config);
      }
    }
    if (includeContributed) {
      configs.addAll(contributedConfigs.get().values());
    }
    return configs;
  }

  public @Nullable ConfigEvaluationState getConfigEvaluationState(VirtualFile file) {
    ConfigEntry entry = configData.get(file);
    if (entry == null) return null;
    return new ConfigEvaluationState(entry.status, entry.error);
  }

  public boolean isInitialized() {
    return initialized;
  }

  public boolean getHasExplicitConfiguration() {
    return !configData.isEmpty();
  }

  private @Nullable GraphQLConfigOverride findOverriddenConfig(PsiFile file) {
    return LanguageCachedValueUtil.getCachedValue(file, CONFIG_OVERRIDE_FILE_KEY, () ->
      CachedValueProvider.Result.create(findOverriddenConfigImpl(file), file, scopeDependency)
    );
  }

  private @Nullable GraphQLConfigOverride findOverriddenConfigImpl(PsiFile file) {
    if (file instanceof GraphQLFile && ScratchUtil.isScratch(file.getVirtualFile())) {
      GraphQLConfigOverridePath override = getContentDependentOverridePath(file);
      if (override != null) {
        VirtualFile virtualFile = findFileByPath(override.getPath());
        if (virtualFile != null) {
          if (virtualFile.isDirectory()) {
            VirtualFile configFile = findConfigFileInDirectory(virtualFile);
            return configFile != null ? new GraphQLConfigOverride(configFile, override.getProject()) : null;
          }
          else {
            return new GraphQLConfigOverride(virtualFile, override.getProject());
          }
        }
      }

      VirtualFile projectDir = project.getBaseDir();
      VirtualFile configFile = projectDir != null ? findConfigFileInDirectory(projectDir) : null;
      return configFile != null ? new GraphQLConfigOverride(configFile, null) : null;
    }

    return null;
  }

  private @Nullable VirtualFile findFileByPath(String path) {
    if (Application.get().isUnitTestMode()) {
      return TempFileSystem.getInstance().findFileByPath(path);
    }

    return StandardFileSystems.local().findFileByPath(path);
  }

  private @Nullable GraphQLConfigOverridePath getContentDependentOverridePath(PsiFile file) {
    if (!(file instanceof GraphQLFile)) {
      return null;
    }

    return LanguageCachedValueUtil.getCachedValue(file, CONFIG_OVERRIDE_PATH_KEY, () -> {
      PsiElement firstChild = file.getFirstChild();
      PsiElement start = firstChild instanceof PsiWhiteSpace ? PsiTreeUtil.skipWhitespacesForward(firstChild) : firstChild;
      GraphQLConfigOverridePath override = null;
      PsiElement element = start;
      while (element != null) {
        override = GraphQLUtil.parseOverrideConfigComment(element.getText());
        if (override != null) {
          break;
        }
        PsiElement next = PsiTreeUtil.skipWhitespacesForward(element);
        element = next instanceof PsiComment ? next : null;
      }

      return CachedValueProvider.Result.create(override, file);
    });
  }

  @RequiredReadAction
  public @Nullable GraphQLConfigSearchResult findConfig(PsiFile context) {
    return LanguageCachedValueUtil.getCachedValue(context, CONFIG_CLOSEST, () -> {
      GraphQLConfigOverride overriddenConfig = findOverriddenConfig(context);
      if (overriddenConfig != null) {
        GraphQLConfig config = getForConfigFile(overriddenConfig.getFile());
        if (config != null) {
          String projectName = overriddenConfig.getProjectName();
          return CachedValueProvider.Result.create(
            new GraphQLConfigSearchResult(config, projectName != null ? projectName : GraphQLConfig.DEFAULT_PROJECT),
            scopeDependency
          );
        }
      }

      VirtualFile from = GraphQLPsiUtil.getPhysicalVirtualFile(context);

      VirtualFile sourceFile = generatedSourcesManager.getSourceFile(from);
      if (sourceFile == null) {
        sourceFile = remoteSchemasRegistry.getSourceFile(from);
      }
      if (sourceFile != null) {
        from = sourceFile;
      }

      GraphQLConfig config = findConfigInParents(from);
      return CachedValueProvider.Result.create(
        config != null ? new GraphQLConfigSearchResult(config) : null,
        scopeDependency
      );
    });
  }

  private @Nullable GraphQLConfig findConfigInParents(@Nullable VirtualFile file) {
    if (file == null || ScratchUtil.isScratch(file)) return null;

    ConcurrentMap<VirtualFile, Optional<GraphQLConfig>> cache = configsInParentDirectories.getValue();
    Optional<GraphQLConfig> prev = cache.get(file);
    if (prev != null) {
      return prev.orElse(null);
    }

    Map<VirtualFile, GraphQLConfig> contributedConfigsSnapshot = contributedConfigs.get();

    SimpleReference<GraphQLConfig> config = new SimpleReference<>();
    SimpleReference<GraphQLConfig> fallback = new SimpleReference<>();

    GraphQLResolveUtil.processDirectoriesUpToContentRoot(project, file, dir -> {
      GraphQLConfig candidate = contributedConfigsSnapshot.get(dir);
      if (fallback.isNull() && candidate != null) {
        fallback.set(candidate);
      }

      VirtualFile configFile = findConfigFileInDirectory(dir);
      if (configFile != null) {
        if (shouldSkipConfig(configFile)) {
          return true;
        }
        else {
          config.set(getForConfigFile(configFile));
          return false;
        }
      }
      else {
        return true;
      }
    });

    if (config.isNull()) {
      config.set(fallback.get());
    }

    Optional<GraphQLConfig> result = Optional.ofNullable(config.get());
    Optional<GraphQLConfig> existing = cache.putIfAbsent(file, result);
    return (existing != null ? existing : result).orElse(null);
  }

  private boolean shouldSkipConfig(VirtualFile candidate) {
    if (Application.get().getExtensionPoint(GraphQLConfigSearchCustomizer.class)
      .anyMatchSafe(it -> it.isIgnoredConfig(project, candidate))) {
      return true;
    }

    if (!GraphQLConfigConstants.OPTIONAL_CONFIG_NAMES.contains(candidate.getName())) {
      return false;
    }

    ConfigEntry configEntry = configData.get(candidate);
    if (configEntry == null) return true;
    return configEntry.status != GraphQLConfigEvaluationStatus.SUCCESS;
  }

  @RequiredReadAction
  public @Nullable VirtualFile findConfigFileInDirectory(VirtualFile dir) {
    if (!dir.isDirectory()) return null;

    ConcurrentMap<VirtualFile, Optional<VirtualFile>> cache = configFileInDirectory.getValue();
    Optional<VirtualFile> prev = cache.get(dir);
    if (prev != null) {
      return prev.orElse(null);
    }
    Map<String, VirtualFile> candidates = new HashMap<>();
    VirtualFile[] children = dir.getChildren();
    if (children != null) {
      for (VirtualFile child : children) {
        if (GraphQLConfigConstants.CONFIG_NAMES.contains(child.getName())) {
          candidates.put(child.getName(), child);
        }
      }
    }
    VirtualFile found = null;
    for (String name : GraphQLConfigConstants.CONFIG_NAMES) {
      if (candidates.containsKey(name)) {
        found = candidates.get(name);
        break;
      }
    }
    Optional<VirtualFile> result = Optional.ofNullable(found);
    Optional<VirtualFile> existing = cache.putIfAbsent(dir, result);
    return (existing != null ? existing : result).orElse(null);
  }

  public void invalidate() {
    invalidate(null);
  }

  public void invalidate(@Nullable VirtualFile configFile) {
    if (project.isDisposed()) return;

    if (LOG.isTraceEnabled()) {
      LOG.trace(new Throwable("Invalidating GraphQL config" + (configFile == null ? "" : " for " + configFile)));
    }

    if (configFile != null) {
      ConfigEntry entry = configData.get(configFile);
      if (entry != null) {
        entry.invalidated.set(true);
      }
    }
    else {
      initialized = false;
      configData.clear();
      contributedConfigs.set(Collections.emptyMap());
    }

    pendingInvalidation.set(true);
    scheduleConfigurationReload();
  }

  public void scheduleConfigurationReload() {
    if (project.isDisposed()) return;
    // reload configuration manually when needed in tests
    if (Application.get().isUnitTestMode()) return;

    if (LOG.isTraceEnabled()) {
      LOG.trace(new Throwable("Scheduling GraphQL config reload"));
    }

    synchronized (reloadLock) {
      if (reloadRequest != null) {
        reloadRequest.cancel(false);
      }
      reloadRequest = AppExecutorUtil.getAppScheduledExecutorService()
        .schedule(this::reloadScheduled, CONFIG_RELOAD_DELAY, TimeUnit.MILLISECONDS);
    }
  }

  private void reloadScheduled() {
    synchronized (reloadLock) {
      reloadRequest = null;
      reloadQueue = reloadQueue
        .handle((result, error) -> null)
        .thenCompose(ignored -> reload().thenApply(result -> null))
        .whenComplete((result, error) -> {
          Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
          if (cause != null && !(cause instanceof ProcessCanceledException) && !GraphQLConcurrencyUtil.isCancellation(cause)) {
            LOG.error("GraphQL configuration reload failed", cause);
          }
        });
    }
  }

  public CompletableFuture<?> reload() {
    if (project.isDisposed()) {
      return CompletableFuture.completedFuture(null);
    }
    ProgressManager.checkCanceled();

    return Coroutine
      .first(CompletableFutureStep.<Object, Set<VirtualFile>>await(ignored -> findConfigFilesInSmartMode()))
      .then(CompletableFutureStep.<Set<VirtualFile>, Set<VirtualFile>>await(this::saveModifiedDocuments))
      .then(CodeExecution.<Set<VirtualFile>, Boolean>apply(this::reloadConfigData))
      .then(CompletableFutureStep.<Boolean, Boolean>await(this::dropPsiCaches))
      .then(CodeExecution.<Boolean, Void>apply(this::notifyConfigurationChanged))
      .runAsync(CoroutineScope.of(project.coroutineContext()), null)
      .toFuture();
  }

  private CompletableFuture<Set<VirtualFile>> findConfigFilesInSmartMode() {
    CompletableFuture<Set<VirtualFile>> result = new CompletableFuture<>();
    ReadAction.nonBlocking(configFiles::getValue)
      .inSmartMode(project)
      .expireWith(GraphQLPluginDisposable.getInstance(project))
      .submit(AppExecutorUtil.getAppExecutorService())
      .onSuccess(result::complete)
      .onError(result::completeExceptionally);
    return result;
  }

  private boolean reloadConfigData(Set<VirtualFile> discoveredConfigFiles) {
    GraphQLConfigLoader loader = GraphQLConfigLoader.getInstance(project);
    boolean explicitInvalidation = pendingInvalidation.getAndSet(false);
    boolean hasChanged = configData.keySet().removeIf(it -> !it.isValid() || !discoveredConfigFiles.contains(it));

    for (VirtualFile file : discoveredConfigFiles) {
      ProgressManager.checkCanceled();
      VirtualFile parent = file.getParent();
      VirtualFile dir = parent != null && parent.isValid() && parent.isDirectory() ? parent : null;
      if (!file.isValid() || dir == null) {
        continue;
      }

      long timeStamp = file.getTimeStamp();
      ConfigEntry cached = configData.get(file);
      if (cached != null && cached.timeStamp == timeStamp && !cached.invalidated.getAndSet(false)) {
        continue;
      }

      GraphQLConfigLoader.Result result = loader.load(file);
      GraphQLRawConfig data = result.getData();
      ConfigEntry entry = new ConfigEntry(
        new GraphQLConfig(project, dir, file, data != null ? data : GraphQLRawConfig.EMPTY),
        timeStamp,
        result.getStatus(),
        result.getError()
      );

      if (cached == null) {
        configData.putIfAbsent(file, entry);
      }
      else {
        configData.replace(file, cached, entry);
      }

      hasChanged = true;
    }

    if (pollConfigContributors(explicitInvalidation)) {
      hasChanged = true;
    }

    boolean shouldNotifyConfigurationChange = hasChanged ||
                                              explicitInvalidation ||
                                              !initialized;

    if (shouldNotifyConfigurationChange) {
      if (LOG.isDebugEnabled()) {
        LOG.debug("GraphQL configuration changed: hasChanged=" + hasChanged + ", explicitInvalidation=" + explicitInvalidation +
                  ", initialized=" + initialized + " ");
      }

      updateModificationTrackers();
    }

    return shouldNotifyConfigurationChange;
  }

  private boolean pollConfigContributors(boolean explicitInvalidation) {
    Map<VirtualFile, GraphQLConfig> prevSnapshot = contributedConfigs.get();
    Set<GraphQLConfig> prevContributed = new LinkedHashSet<>(prevSnapshot.values());
    Set<GraphQLConfig> updatedContributed = new LinkedHashSet<>();
    Application.get().getExtensionPoint(GraphQLConfigContributor.class)
      .forEach(it -> updatedContributed.addAll(it.contributeConfigs(project)));

    if (prevContributed.isEmpty() && updatedContributed.isEmpty()) {
      return false;
    }

    if (!prevContributed.equals(updatedContributed) || explicitInvalidation) {
      Map<VirtualFile, GraphQLConfig> updatedSnapshot = new LinkedHashMap<>();
      for (GraphQLConfig config : updatedContributed) {
        updatedSnapshot.put(config.getDir(), config);
      }
      if (contributedConfigs.compareAndSet(prevSnapshot, updatedSnapshot)) {
        LOG.info("contributed configs changed");
        if (LOG.isDebugEnabled()) {
          LOG.debug("contributed configs: new=" + updatedContributed + ", previous=" + prevContributed);
        }
        return true;
      }
      else {
        // concurrent modification, let's try again later
        scheduleConfigurationReload();
        return false;
      }
    }
    else {
      return false;
    }
  }

  @Override
  public void onEnvironmentChanged() {
    Set<VirtualFile> filesToInvalidate = new LinkedHashSet<>();
    for (ConfigEntry entry : configData.values()) {
      GraphQLConfig config = entry.config;
      if (config == null) {
        continue;
      }
      for (GraphQLProjectConfig projectConfig : config.getProjects().values()) {
        if (!projectConfig.getEnvironment().getVariables().isEmpty()) {
          VirtualFile file = projectConfig.getFile();
          filesToInvalidate.add(file != null ? file : projectConfig.getDir());
        }
      }
    }
    filesToInvalidate.forEach(this::invalidate);
  }

  private CompletableFuture<Boolean> dropPsiCaches(boolean shouldNotifyConfigurationChange) {
    if (!shouldNotifyConfigurationChange || project.isDisposed()) {
      return CompletableFuture.completedFuture(shouldNotifyConfigurationChange);
    }

    return project.getUIAccess().giveAsync(() -> {
      WriteAction.run(() -> PsiManager.getInstance(project).dropPsiCaches());
      return true;
    });
  }

  private @Nullable Void notifyConfigurationChanged(boolean shouldNotifyConfigurationChange) {
    if (shouldNotifyConfigurationChange && !project.isDisposed()) {
      DaemonCodeAnalyzer.getInstance(project).restart();
      project.getMessageBus().syncPublisher(GraphQLConfigListener.class).onConfigurationChanged();
    }

    initialized = true;
    return null;
  }

  private void updateModificationTrackers() {
    modificationTracker.incModificationCount();
    scopeDependency.update();
  }

  private CompletableFuture<Set<VirtualFile>> saveModifiedDocuments(Set<VirtualFile> files) {
    if (files.isEmpty() || project.isDisposed()) return CompletableFuture.completedFuture(files);
    FileDocumentManager fileDocumentManager = FileDocumentManager.getInstance();
    boolean anyFileModified = ReadAction.compute(() -> files.stream().anyMatch(fileDocumentManager::isFileModified));
    if (!anyFileModified) {
      return CompletableFuture.completedFuture(files);
    }

    return project.getUIAccess().giveAsync(() -> {
      List<Document> documents = ReadAction.compute(() -> files.stream()
        .filter(VirtualFile::isValid)
        .map(fileDocumentManager::getDocument)
        .filter(Objects::nonNull)
        .toList());

      for (Document document : documents) {
        ProgressManager.checkCanceled();
        fileDocumentManager.saveDocument(document);
      }
      return files;
    });
  }

  /**
   * Cached inside of {@link #configFiles}, do not use directly.
   */
  private Set<VirtualFile> queryAllConfigFiles() {
    GlobalSearchScope scope = GlobalSearchScope.projectScope(project);
    Set<VirtualFile> files = new LinkedHashSet<>();
    for (String name : GraphQLConfigConstants.CONFIG_NAMES) {
      files.addAll(FilenameIndex.getVirtualFilesByName(project, name, scope));
    }
    Set<VirtualFile> result = new LinkedHashSet<>();
    for (VirtualFile file : files) {
      if (Application.get().getExtensionPoint(GraphQLConfigSearchCustomizer.class)
        .noneMatchSafe(it -> it.isIgnoredConfig(project, file))) {
        result.add(file);
      }
    }
    return result;
  }

  private static final class ConfigEntry {
    private final @Nullable GraphQLConfig config;
    private final long timeStamp;
    private final GraphQLConfigEvaluationStatus status;
    private final @Nullable Throwable error;
    private final AtomicBoolean invalidated = new AtomicBoolean(false);

    private ConfigEntry(@Nullable GraphQLConfig config,
                        long timeStamp,
                        GraphQLConfigEvaluationStatus status,
                        @Nullable Throwable error) {
      this.config = config;
      this.timeStamp = timeStamp;
      this.status = status;
      this.error = error;
    }
  }

  @Override
  public long getModificationCount() {
    return modificationTracker.getModificationCount();
  }

  public static final class ConfigEvaluationState {
    private final GraphQLConfigEvaluationStatus status;
    private final @Nullable Throwable error;

    public ConfigEvaluationState(GraphQLConfigEvaluationStatus status, @Nullable Throwable error) {
      this.status = status;
      this.error = error;
    }

    public GraphQLConfigEvaluationStatus getStatus() {
      return status;
    }

    public @Nullable Throwable getError() {
      return error;
    }

    @Override
    public boolean equals(Object o) {
      if (this == o) {
        return true;
      }
      if (!(o instanceof ConfigEvaluationState that)) {
        return false;
      }
      return status == that.status && Objects.equals(error, that.error);
    }

    @Override
    public int hashCode() {
      return Objects.hash(status, error);
    }

    @Override
    public String toString() {
      return "ConfigEvaluationState(status=" + status + ", error=" + error + ")";
    }
  }
}
