package com.intellij.lang.jsgraphql.ide.config.model;

import com.intellij.json.JsonFileType;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigUtil;
import com.intellij.lang.jsgraphql.ide.config.env.GraphQLConfigEnvironment;
import com.intellij.lang.jsgraphql.ide.config.env.GraphQLEnvironmentSnapshot;
import com.intellij.lang.jsgraphql.ide.config.env.GraphQLExpandVariableContext;
import com.intellij.lang.jsgraphql.ide.config.loader.GraphQLRawConfig;
import com.intellij.lang.jsgraphql.ide.config.loader.GraphQLRawProjectConfig;
import com.intellij.lang.jsgraphql.ide.introspection.remote.GraphQLRemoteSchemasRegistry;
import com.intellij.lang.jsgraphql.ide.introspection.source.GraphQLGeneratedSourcesManager;
import com.intellij.lang.jsgraphql.ide.resolve.GraphQLScopeDependency;
import com.intellij.lang.jsgraphql.psi.GraphQLPsiUtil;
import consulo.application.util.CachedValue;
import consulo.application.util.CachedValueProvider;
import consulo.application.util.CachedValuesManager;
import consulo.language.psi.PsiFile;
import consulo.project.Project;
import consulo.util.collection.ContainerUtil;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentMap;

public final class GraphQLConfig {
  public static final String DEFAULT_PROJECT = "default";

  private final Project project;
  private final VirtualFile dir;
  private final @Nullable VirtualFile file;
  private final GraphQLRawConfig rawData;

  private final GraphQLGeneratedSourcesManager generatedSourcesManager;
  private final GraphQLRemoteSchemasRegistry remoteSchemasRegistry;

  /**
   * Empty if it doesn't contain any explicit file patterns,
   * so it becomes a default config for the files under this root.
   */
  private final boolean isEmpty;

  private final Map<String, GraphQLProjectConfig> projects;

  /**
   * A first project config without `include` and `exclude` specified.
   */
  private final @Nullable GraphQLProjectConfig fallback;

  /**
   * NULL config to store as weak referenced value in {@link #fileToProjectCache}. Shouldn't be exposed to the outside of the class.
   */
  private final GraphQLProjectConfig nullConfig;

  private final CachedValue<ConcurrentMap<VirtualFile, GraphQLProjectConfig>> fileToProjectCache;

  public GraphQLConfig(Project project, VirtualFile dir, @Nullable VirtualFile file, GraphQLRawConfig rawData) {
    this.project = project;
    this.dir = dir;
    this.file = file;
    this.rawData = rawData;

    generatedSourcesManager = GraphQLGeneratedSourcesManager.getInstance(project);
    remoteSchemasRegistry = GraphQLRemoteSchemasRegistry.getInstance(project);

    isEmpty = isNullOrEmpty(rawData.getSchema()) &&
              isNullOrEmpty(rawData.getProjects()) &&
              isNullOrEmpty(rawData.getInclude()) &&
              isNullOrEmpty(rawData.getExclude());

    projects = initProjects();

    fallback = findFallbackConfig();

    nullConfig = new GraphQLProjectConfig(
      project, "NULL", GraphQLRawProjectConfig.EMPTY, null, GraphQLEnvironmentSnapshot.EMPTY, this
    );

    fileToProjectCache = CachedValuesManager.getManager(project).createCachedValue(() -> CachedValueProvider.Result.create(
      ContainerUtil.createConcurrentWeakValueMap(),
      GraphQLScopeDependency.getInstance(project)
    ));
  }

  private static boolean isNullOrEmpty(@Nullable Collection<?> collection) {
    return collection == null || collection.isEmpty();
  }

  private static boolean isNullOrEmpty(@Nullable Map<?, ?> map) {
    return map == null || map.isEmpty();
  }

  public VirtualFile getDir() {
    return dir;
  }

  public @Nullable VirtualFile getFile() {
    return file;
  }

  public GraphQLRawConfig getRawData() {
    return rawData;
  }

  public boolean isEmpty() {
    return isEmpty;
  }

  public @Nullable GraphQLProjectConfig getFallback() {
    return fallback;
  }

  private Map<String, GraphQLProjectConfig> initProjects() {
    GraphQLRawProjectConfig root = new GraphQLRawProjectConfig(
      rawData.getSchema(), rawData.getDocuments(), rawData.getExtensions(), rawData.getInclude(), rawData.getExclude()
    );

    GraphQLConfigEnvironment environment = GraphQLConfigEnvironment.getInstance(project);
    Map<String, GraphQLRawProjectConfig> rawProjects = rawData.getProjects();
    Map<String, GraphQLProjectConfig> result = new LinkedHashMap<>();
    if (rawProjects == null || rawProjects.isEmpty()) {
      GraphQLEnvironmentSnapshot snapshot =
        environment.createSnapshot(GraphQLExpandVariableContext.extractEnvironmentVariables(project, isLegacy(), root), dir);
      result.put(DEFAULT_PROJECT, new GraphQLProjectConfig(project, DEFAULT_PROJECT, root, null, snapshot, this));
    }
    else {
      rawProjects.forEach((name, config) -> {
        GraphQLEnvironmentSnapshot snapshot =
          environment.createSnapshot(GraphQLExpandVariableContext.extractEnvironmentVariables(project, isLegacy(), config, root), dir);
        result.put(name, new GraphQLProjectConfig(project, name, config, root, snapshot, this));
      });
    }
    return result;
  }

  private @Nullable GraphQLProjectConfig findFallbackConfig() {
    for (GraphQLProjectConfig config : projects.values()) {
      if (config.getInclude().isEmpty() && config.getExclude().isEmpty()) {
        return config;
      }
    }
    return null;
  }

  public @Nullable GraphQLProjectConfig findProject() {
    return findProject(null);
  }

  public @Nullable GraphQLProjectConfig findProject(@Nullable String name) {
    return name == null ? getDefault() : projects.get(name);
  }

  public Map<String, GraphQLProjectConfig> getProjects() {
    return new LinkedHashMap<>(projects);
  }

  public @Nullable GraphQLProjectConfig getDefault() {
    return projects.get(DEFAULT_PROJECT);
  }

  public boolean hasOnlyDefaultProject() {
    return projects.size() == 1 && getDefault() != null;
  }

  public boolean isLegacy() {
    return GraphQLConfigUtil.isLegacyConfig(file);
  }

  public @Nullable GraphQLProjectConfig match(PsiFile context) {
    VirtualFile virtualFile = GraphQLPsiUtil.getPhysicalVirtualFile(context);
    return virtualFile != null ? match(virtualFile) : null;
  }

  private @Nullable GraphQLProjectConfig match(VirtualFile virtualFile) {
    ConcurrentMap<VirtualFile, GraphQLProjectConfig> cache = fileToProjectCache.getValue();
    GraphQLProjectConfig cachedResult = cache.get(virtualFile);
    if (cachedResult != null) {
      return cachedResult != nullConfig ? cachedResult : null;
    }

    GraphQLProjectConfig found = findProjectForFile(virtualFile);
    GraphQLProjectConfig result = found != null ? found : nullConfig;
    GraphQLProjectConfig existing = cache.putIfAbsent(virtualFile, result);
    GraphQLProjectConfig actual = existing != null ? existing : result;
    return actual != nullConfig ? actual : null;
  }

  private @Nullable GraphQLProjectConfig findProjectForFile(VirtualFile virtualFile) {
    if (requiresSchemaStrictMatch(virtualFile)) {
      for (GraphQLProjectConfig config : projects.values()) {
        // more strict than matching for regular project files
        if (config.matchesSchema(virtualFile)) {
          return config;
        }
      }

      return null;
    }

    for (GraphQLProjectConfig config : projects.values()) {
      if (config.matches(virtualFile)) {
        return config;
      }
    }

    return fallback;
  }

  public boolean requiresSchemaStrictMatch(VirtualFile virtualFile) {
    return virtualFile.getFileType() == JsonFileType.INSTANCE ||
           generatedSourcesManager.isGeneratedFile(virtualFile) ||
           generatedSourcesManager.isSourceForGeneratedFile(virtualFile) ||
           remoteSchemasRegistry.isRemoteSchemaFile(virtualFile);
  }

  public GraphQLEnvironmentSnapshot getEnvironment() {
    Map<String, @Nullable String> variables = new LinkedHashMap<>();
    for (GraphQLProjectConfig config : projects.values()) {
      variables.putAll(config.getEnvironment().getVariables());
    }
    return new GraphQLEnvironmentSnapshot(variables);
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof GraphQLConfig that)) {
      return false;
    }
    return project.equals(that.project) &&
           dir.equals(that.dir) &&
           Objects.equals(file, that.file) &&
           rawData.equals(that.rawData);
  }

  @Override
  public int hashCode() {
    return Objects.hash(project, dir, file, rawData);
  }

  @Override
  public String toString() {
    return "GraphQLConfig(project=" + project + ", dir=" + dir + ", file=" + file + ", rawData=" + rawData + ")";
  }
}
