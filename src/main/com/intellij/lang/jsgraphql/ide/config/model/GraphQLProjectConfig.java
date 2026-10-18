package com.intellij.lang.jsgraphql.ide.config.model;

import com.intellij.lang.jsgraphql.GraphQLUtil;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigUtil;
import com.intellij.lang.jsgraphql.ide.config.env.GraphQLEnvironmentSnapshot;
import com.intellij.lang.jsgraphql.ide.config.env.GraphQLExpandVariableContext;
import com.intellij.lang.jsgraphql.ide.config.loader.GraphQLConfigKeys;
import com.intellij.lang.jsgraphql.ide.config.loader.GraphQLRawEndpoint;
import com.intellij.lang.jsgraphql.ide.config.loader.GraphQLRawProjectConfig;
import com.intellij.lang.jsgraphql.ide.config.loader.GraphQLRawSchemaPointer;
import com.intellij.lang.jsgraphql.ide.config.scope.GraphQLConfigGlobMatcher;
import com.intellij.lang.jsgraphql.ide.config.scope.GraphQLConfigSchemaScope;
import com.intellij.lang.jsgraphql.ide.config.scope.GraphQLConfigScope;
import com.intellij.lang.jsgraphql.ide.config.scope.GraphQLFileMatcherCache;
import com.intellij.lang.jsgraphql.ide.introspection.remote.GraphQLRemoteSchemasRegistry;
import com.intellij.lang.jsgraphql.ide.introspection.source.GraphQLGeneratedSourcesManager;
import com.intellij.lang.jsgraphql.ide.resolve.GraphQLScopeDependency;
import com.intellij.lang.jsgraphql.ide.resolve.GraphQLScopeProvider;
import com.intellij.lang.jsgraphql.psi.GraphQLPsiUtil;
import com.intellij.lang.jsgraphql.schema.library.GraphQLLibraryAttachmentScope;
import com.intellij.lang.jsgraphql.schema.library.GraphQLLibraryManager;
import consulo.application.util.CachedValue;
import consulo.application.util.CachedValueProvider;
import consulo.application.util.CachedValuesManager;
import consulo.language.psi.PsiFile;
import consulo.language.psi.scope.GlobalSearchScope;
import consulo.module.content.ProjectFileIndex;
import consulo.project.Project;
import consulo.util.io.FileUtil;
import consulo.util.lang.StringUtil;
import consulo.util.lang.lazy.LazyValue;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

// NOTE: update hashCode and equals when changed
public final class GraphQLProjectConfig {
  private final Project project;
  private final String name;
  private final GraphQLRawProjectConfig rawData;
  private final @Nullable GraphQLRawProjectConfig defaultData;
  private final GraphQLEnvironmentSnapshot environment;
  private final GraphQLConfig rootConfig;

  private final VirtualFile dir;

  private final @Nullable VirtualFile file;

  private final boolean isRootEmpty;

  private final boolean isLegacy;

  private final List<GraphQLSchemaPointer> schema;

  private final List<String> documents;

  private final Map<String, @Nullable Object> extensions;

  private final List<String> include;

  private final List<String> exclude;

  private final LazyValue<List<GraphQLConfigEndpoint>> endpoints = LazyValue.atomicNotNull(this::buildEndpoints);

  private final boolean isDefault;

  private final LazyValue<List<String>> outOfScopePaths = LazyValue.notNull(() -> {
    List<String> result = new ArrayList<>();
    for (GraphQLSchemaPointer pointer : getSchema()) {
      String filePath = pointer.getFilePath();
      if (filePath != null && filePath.startsWith("..")) {
        result.add(FileUtil.toCanonicalPath(FileUtil.join(getDir().getPath(), FileUtil.toSystemIndependentName(filePath))));
      }
    }
    return result;
  });

  private final LazyValue<List<String>> absolutePaths = LazyValue.notNull(() -> {
    List<String> result = new ArrayList<>();
    for (GraphQLSchemaPointer pointer : getSchema()) {
      String filePath = pointer.getFilePath();
      if (filePath != null && FileUtil.isAbsolute(filePath)) {
        result.add(filePath);
      }
    }
    return result;
  });

  private final CachedValue<GraphQLFileMatcherCache> matchingCache;

  private final CachedValue<GraphQLFileMatcherCache> matchingSchemaCache;

  private final CachedValue<GlobalSearchScope> scopeCached;

  private final CachedValue<GlobalSearchScope> schemaScopeCached;

  public GraphQLProjectConfig(Project project,
                              String name,
                              GraphQLRawProjectConfig rawData,
                              @Nullable GraphQLRawProjectConfig defaultData,
                              GraphQLEnvironmentSnapshot environment,
                              GraphQLConfig rootConfig) {
    this.project = project;
    this.name = name;
    this.rawData = rawData;
    this.defaultData = defaultData;
    this.environment = environment;
    this.rootConfig = rootConfig;

    dir = rootConfig.getDir();

    file = rootConfig.getFile();

    isRootEmpty = rootConfig.isEmpty();

    isLegacy = GraphQLConfigUtil.isLegacyConfig(file);

    List<GraphQLRawSchemaPointer> rawSchema = rawData.getSchema() != null ? rawData.getSchema() : defaultData != null ? defaultData.getSchema() : null;
    if (rawSchema != null) {
      List<GraphQLSchemaPointer> pointers = new ArrayList<>(rawSchema.size());
      for (GraphQLRawSchemaPointer it : rawSchema) {
        GraphQLSchemaPointer pointer = new GraphQLSchemaPointer(project, dir, it, isLegacy, environment);
        String outputPath = pointer.getOutputPath();
        if (pointer.isRemote() && !StringUtil.isEmpty(outputPath)) {
          GraphQLRemoteSchemasRegistry.getInstance(project).associate(outputPath, file != null ? file.getPath() : dir.getPath());
        }
        pointers.add(pointer);
      }
      schema = pointers;
    }
    else {
      schema = Collections.emptyList();
    }

    documents = expandList(rawData.getDocuments() != null ? rawData.getDocuments() : defaultData != null ? defaultData.getDocuments() : null);

    Map<String, @Nullable Object> extensions = new LinkedHashMap<>();
    if (defaultData != null && defaultData.getExtensions() != null) {
      extensions.putAll(defaultData.getExtensions());
    }
    if (rawData.getExtensions() != null) {
      extensions.putAll(rawData.getExtensions());
    }
    this.extensions = extensions;

    include = expandList(rawData.getInclude() != null ? rawData.getInclude() : defaultData != null ? defaultData.getInclude() : null);

    exclude = expandList(rawData.getExclude() != null ? rawData.getExclude() : defaultData != null ? defaultData.getExclude() : null);

    isDefault = GraphQLConfig.DEFAULT_PROJECT.equals(name);

    matchingCache = GraphQLFileMatcherCache.newInstance(project);

    matchingSchemaCache = GraphQLFileMatcherCache.newInstance(project);

    CachedValuesManager cachedValuesManager = CachedValuesManager.getManager(project);
    scopeCached = cachedValuesManager.createCachedValue(() -> CachedValueProvider.Result.create(
      GraphQLScopeProvider.createScope(project, new GraphQLConfigScope(project, getBaseScope(), this), dir),
      GraphQLScopeDependency.getInstance(project)
    ));

    schemaScopeCached = cachedValuesManager.createCachedValue(() -> CachedValueProvider.Result.create(
      GraphQLScopeProvider.createScope(project, new GraphQLConfigSchemaScope(project, getBaseScope(), this), dir),
      GraphQLScopeDependency.getInstance(project)
    ));
  }

  private List<String> expandList(@Nullable List<String> list) {
    if (list == null) {
      return Collections.emptyList();
    }
    List<String> expanded = GraphQLExpandVariableContext.expandVariables(list, getExpandContext());
    return expanded != null ? expanded : Collections.emptyList();
  }

  public String getName() {
    return name;
  }

  public GraphQLRawProjectConfig getRawData() {
    return rawData;
  }

  public @Nullable GraphQLRawProjectConfig getDefaultData() {
    return defaultData;
  }

  public GraphQLEnvironmentSnapshot getEnvironment() {
    return environment;
  }

  public GraphQLConfig getRootConfig() {
    return rootConfig;
  }

  public VirtualFile getDir() {
    return dir;
  }

  public @Nullable VirtualFile getFile() {
    return file;
  }

  public boolean isRootEmpty() {
    return isRootEmpty;
  }

  public boolean isLegacy() {
    return isLegacy;
  }

  public List<GraphQLSchemaPointer> getSchema() {
    return schema;
  }

  public List<String> getDocuments() {
    return documents;
  }

  public Map<String, @Nullable Object> getExtensions() {
    return extensions;
  }

  public List<String> getInclude() {
    return include;
  }

  public List<String> getExclude() {
    return exclude;
  }

  public List<GraphQLConfigEndpoint> getEndpoints() {
    return endpoints.get();
  }

  public boolean isDefault() {
    return isDefault;
  }

  // need to create a new one for each invocation, because it has its own state
  private GraphQLExpandVariableContext getExpandContext() {
    return new GraphQLExpandVariableContext(project, dir, isLegacy, environment);
  }

  private GlobalSearchScope getBaseScope() {
    return GlobalSearchScope
      .allScope(project)
      .union(GraphQLGeneratedSourcesManager.getInstance(project).createGeneratedSourcesScope())
      .union(GraphQLRemoteSchemasRegistry.getInstance(project).createRemoteIntrospectionScope())
      .union(GraphQLLibraryManager.getInstance(project).createScope(project, GraphQLLibraryAttachmentScope.PROJECT));
  }

  public GlobalSearchScope getScope() {
    return scopeCached.getValue();
  }

  public GlobalSearchScope getSchemaScope() {
    return schemaScopeCached.getValue();
  }

  public boolean matches(PsiFile context) {
    VirtualFile virtualFile = GraphQLPsiUtil.getPhysicalVirtualFile(context);
    return virtualFile != null && matches(virtualFile);
  }

  public boolean matches(VirtualFile virtualFile) {
    return matchingCache.getValue().match(virtualFile, this::matchesImpl);
  }

  private boolean matchesImpl(VirtualFile virtualFile) {
    GraphQLGeneratedSourcesManager generatedSourcesManager = GraphQLGeneratedSourcesManager.getInstance(project);
    if (generatedSourcesManager.isGeneratedFile(virtualFile)) {
      VirtualFile sourceFile = generatedSourcesManager.getSourceFile(virtualFile);
      return sourceFile != null && matches(sourceFile);
    }

    boolean isSchemaOrDocument = matchPattern(virtualFile, schema) || matchPattern(virtualFile, documents);
    if (isSchemaOrDocument) {
      return true;
    }

    return isIncluded(virtualFile);
  }

  public boolean matchesSchema(PsiFile context) {
    VirtualFile virtualFile = GraphQLPsiUtil.getPhysicalVirtualFile(context);
    return virtualFile != null && matchesSchema(virtualFile);
  }

  public boolean matchesSchema(VirtualFile virtualFile) {
    return matchingSchemaCache.getValue().match(virtualFile, this::matchesSchemaImpl);
  }

  private boolean matchesSchemaImpl(VirtualFile virtualFile) {
    GraphQLGeneratedSourcesManager generatedSourcesManager = GraphQLGeneratedSourcesManager.getInstance(project);
    if (generatedSourcesManager.isGeneratedFile(virtualFile)) {
      VirtualFile sourceFile = generatedSourcesManager.getSourceFile(virtualFile);
      return sourceFile != null && matchesSchema(sourceFile);
    }

    boolean isSchema = false;
    for (GraphQLSchemaPointer pointer : schema) {
      if (matchPattern(virtualFile, pointer)) {
        isSchema = true;
        break;
      }
    }
    if (isSchema) {
      return true;
    }

    return isIncluded(virtualFile);
  }

  private boolean isIncluded(VirtualFile virtualFile) {
    if (isIncludedOutOfScopeFile(virtualFile)) {
      return true;
    }

    boolean isExcluded = !exclude.isEmpty() && matchPattern(virtualFile, exclude);
    if (isExcluded) {
      return false;
    }

    return !include.isEmpty() && matchPattern(virtualFile, include);
  }

  public boolean isIncludedOutOfScopeFile(VirtualFile virtualFile) {
    for (String path : outOfScopePaths.get()) {
      if (FileUtil.pathsEqual(path, virtualFile.getPath())) {
        return true;
      }
    }
    return false;
  }

  public boolean isInProjectLibrary(VirtualFile file) {
    if (!ProjectFileIndex.getInstance(project).isInLibrary(file) ||
        !GraphQLLibraryManager.getInstance(project).isLibraryRoot(file, GraphQLLibraryAttachmentScope.PROJECT)) {
      return false;
    }
    for (String path : absolutePaths.get()) {
      if (FileUtil.pathsEqual(path, file.getPath())) {
        return true;
      }
    }
    return false;
  }

  private boolean matchPattern(VirtualFile candidate, @Nullable Object pointer) {
    if (pointer instanceof List<?> list) {
      for (Object item : list) {
        if (matchPattern(candidate, item)) {
          return true;
        }
      }
      return false;
    }
    if (pointer instanceof String pattern) {
      return GraphQLConfigGlobMatcher.getInstance(project).matches(candidate, pattern, dir);
    }
    if (pointer instanceof GraphQLSchemaPointer schemaPointer) {
      if (schemaPointer.isRemote()) {
        return FileUtil.pathsEqual(candidate.getPath(), schemaPointer.getOutputPath());
      }
      else {
        return matchPattern(candidate, schemaPointer.getGlobPath());
      }
    }
    return false;
  }

  private List<GraphQLConfigEndpoint> buildEndpoints() {
    List<GraphQLConfigEndpoint> result = new ArrayList<>();
    for (GraphQLSchemaPointer it : schema) {
      if (it.isRemote()) {
        result.add(new GraphQLConfigEndpoint(
          project,
          new GraphQLRawEndpoint(null, it.getRawData().getPattern(), it.getRawData().getHeaders()),
          dir,
          isLegacy,
          environment,
          it.getRawData(),
          this
        ));
      }
    }

    GraphQLSchemaPointer firstSchema = schema.isEmpty() ? null : schema.get(0);
    GraphQLRawSchemaPointer localIntrospectionPath = firstSchema != null && !firstSchema.isRemote() ? firstSchema.getRawData() : null;
    Map<?, ?> rawEndpoints = GraphQLUtil.asSafely(extensions.get(GraphQLConfigKeys.EXTENSION_ENDPOINTS), Map.class);
    if (rawEndpoints != null) {
      for (Map.Entry<?, ?> entry : rawEndpoints.entrySet()) {
        if (!(entry.getKey() instanceof String endpointName)) {
          continue;
        }

        Object value = entry.getValue();
        GraphQLRawEndpoint rawEndpoint = null;
        if (value instanceof String url) {
          rawEndpoint = new GraphQLRawEndpoint(
            endpointName,
            url,
            Collections.emptyMap(),
            false
          );
        }
        else if (value instanceof Map<?, ?> map) {
          Object url = map.get(GraphQLConfigKeys.EXTENSION_ENDPOINT_URL);
          if (url instanceof String urlString) {
            Map<String, @Nullable Object> headers = GraphQLConfigUtil.parseMap(map.get(GraphQLConfigKeys.HEADERS));
            rawEndpoint = new GraphQLRawEndpoint(
              endpointName,
              urlString,
              headers != null ? headers : Collections.emptyMap(),
              (Boolean)map.get(GraphQLConfigKeys.INTROSPECT)
            );
          }
        }

        if (rawEndpoint != null) {
          result.add(new GraphQLConfigEndpoint(project, rawEndpoint, dir, isLegacy, environment, localIntrospectionPath, this));
        }
      }
    }

    return result;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (o == null || getClass() != o.getClass()) return false;

    GraphQLProjectConfig other = (GraphQLProjectConfig)o;

    if (!project.equals(other.project)) return false;
    if (!name.equals(other.name)) return false;
    if (!rawData.equals(other.rawData)) return false;
    if (!Objects.equals(defaultData, other.defaultData)) return false;
    if (!environment.equals(other.environment)) return false;
    if (!dir.equals(other.dir)) return false;
    if (!Objects.equals(file, other.file)) return false;
    return isRootEmpty == other.isRootEmpty;
  }

  @Override
  public int hashCode() {
    int result = project.hashCode();
    result = 31 * result + name.hashCode();
    result = 31 * result + rawData.hashCode();
    result = 31 * result + (defaultData != null ? defaultData.hashCode() : 0);
    result = 31 * result + environment.hashCode();
    result = 31 * result + dir.hashCode();
    result = 31 * result + (file != null ? file.hashCode() : 0);
    result = 31 * result + Boolean.hashCode(isRootEmpty);
    return result;
  }
}
