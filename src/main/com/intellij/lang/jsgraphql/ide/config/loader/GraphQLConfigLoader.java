package com.intellij.lang.jsgraphql.ide.config.loader;

import com.google.gson.Gson;
import com.intellij.lang.jsgraphql.GraphQLUtil;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigConstants;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigEvaluationStatus;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigUtil;
import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ServiceAPI;
import consulo.annotation.component.ServiceImpl;
import consulo.application.ReadAction;
import consulo.logging.Logger;
import consulo.project.Project;
import consulo.virtualFileSystem.VirtualFile;
import consulo.virtualFileSystem.util.VirtualFileUtil;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.jspecify.annotations.Nullable;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@ServiceAPI(ComponentScope.PROJECT)
@ServiceImpl
@Singleton
public final class GraphQLConfigLoader {
  private static final Logger LOG = Logger.getInstance(GraphQLConfigLoader.class);

  public static GraphQLConfigLoader getInstance(Project project) {
    return project.getInstance(GraphQLConfigLoader.class);
  }

  private final Project project;

  @Inject
  public GraphQLConfigLoader(Project project) {
    this.project = project;
  }

  public Result load(VirtualFile file) {
    Map<?, ?> raw;
    try {
      raw = readData(file);
    }
    catch (Throwable e) {
      LOG.info("Unable to load config: " + file.getPath(), e);
      return new Result(null, GraphQLConfigEvaluationStatus.ERROR, e);
    }
    if (raw == null) {
      return new Result(null, GraphQLConfigEvaluationStatus.EMPTY);
    }

    boolean isLegacy = GraphQLConfigUtil.isLegacyConfig(file);
    GraphQLRawProjectConfig root = parseProjectConfig(raw, isLegacy);
    Map<String, GraphQLRawProjectConfig> projects = null;
    Map<?, ?> rawProjects = GraphQLUtil.asSafely(raw.get(GraphQLConfigKeys.PROJECTS), Map.class);
    if (rawProjects != null) {
      projects = new LinkedHashMap<>();
      for (Map.Entry<?, ?> entry : rawProjects.entrySet()) {
        if (entry.getKey() instanceof String name && entry.getValue() instanceof Map<?, ?> data) {
          projects.put(name, parseProjectConfig(data, isLegacy));
        }
      }
    }

    return new Result(new GraphQLRawConfig(root, projects), GraphQLConfigEvaluationStatus.SUCCESS);
  }

  private GraphQLRawProjectConfig parseProjectConfig(Map<?, ?> data, boolean isLegacy) {
    if (isLegacy) return parseLegacyProjectConfig(data);

    List<GraphQLRawSchemaPointer> schema = parseSchemas(data.get(GraphQLConfigKeys.SCHEMA));
    List<String> documents = parseListOrItem(data.get(GraphQLConfigKeys.DOCUMENTS), String.class);
    Map<String, @Nullable Object> extensions = GraphQLConfigUtil.parseMap(data.get(GraphQLConfigKeys.EXTENSIONS));
    List<String> include = parseListOrItem(data.get(GraphQLConfigKeys.INCLUDE), String.class);
    List<String> exclude = parseListOrItem(data.get(GraphQLConfigKeys.EXCLUDE), String.class);

    return new GraphQLRawProjectConfig(schema, documents, extensions, include, exclude);
  }

  private @Nullable List<GraphQLRawSchemaPointer> parseSchemas(@Nullable Object data) {
    if (data instanceof String string) {
      return List.of(new GraphQLRawSchemaPointer(string));
    }

    if (data instanceof List<?> list) {
      List<GraphQLRawSchemaPointer> result = new ArrayList<>();
      for (Object value : list) {
        GraphQLRawSchemaPointer pointer = null;
        if (value instanceof String string) {
          pointer = new GraphQLRawSchemaPointer(string);
        }
        else if (value instanceof Map<?, ?> map) {
          pointer = parseRemoteSchema(map);
        }
        if (pointer != null) {
          result.add(pointer);
        }
      }
      return result;
    }

    return null;
  }

  private @Nullable GraphQLRawSchemaPointer parseRemoteSchema(Map<?, ?> data) {
    if (data.isEmpty()) return null;
    Map.Entry<?, ?> first = data.entrySet().iterator().next();
    if (!(first.getKey() instanceof String url)) return null;
    Map<?, ?> paramsMap = GraphQLUtil.asSafely(first.getValue(), Map.class);

    Map<String, @Nullable Object> headers = Collections.emptyMap();
    Map<?, ?> rawHeaders = paramsMap != null ? GraphQLUtil.asSafely(paramsMap.get(GraphQLConfigKeys.HEADERS), Map.class) : null;
    if (rawHeaders != null) {
      headers = new LinkedHashMap<>();
      for (Map.Entry<?, ?> entry : rawHeaders.entrySet()) {
        if (entry.getKey() instanceof String header) {
          headers.put(header, entry.getValue());
        }
      }
    }

    Boolean introspect = paramsMap != null ? GraphQLUtil.asSafely(paramsMap.get(GraphQLConfigKeys.INTROSPECT), Boolean.class) : null;

    return new GraphQLRawSchemaPointer(url, headers, introspect);
  }

  private static <T> @Nullable List<T> parseListOrItem(@Nullable Object data, Class<T> type) {
    if (type.isInstance(data)) {
      return List.of(type.cast(data));
    }
    if (data instanceof List<?> list) {
      List<T> result = new ArrayList<>();
      for (Object item : list) {
        if (type.isInstance(item)) {
          result.add(type.cast(item));
        }
      }
      return result;
    }
    return null;
  }

  private GraphQLRawProjectConfig parseLegacyProjectConfig(Map<?, ?> data) {
    List<GraphQLRawSchemaPointer> schemaPath = parseSchemas(data.get(GraphQLConfigKeys.LEGACY_SCHEMA_PATH));
    List<String> includes = parseListOrItem(data.get(GraphQLConfigKeys.LEGACY_INCLUDES), String.class);
    List<String> excludes = parseListOrItem(data.get(GraphQLConfigKeys.LEGACY_EXCLUDES), String.class);
    Map<String, @Nullable Object> extensions = GraphQLConfigUtil.parseMap(data.get(GraphQLConfigKeys.LEGACY_EXTENSIONS));

    return new GraphQLRawProjectConfig(schemaPath, Collections.emptyList(), extensions, includes, excludes);
  }

  private @Nullable Map<?, ?> readData(VirtualFile file) throws IOException {
    String extension = file.getExtension();
    if (extension != null) {
      switch (extension) {
        case "json":
          return readJson(file);
        case "yaml":
        case "yml":
          return readYml(file);
        case "js":
        case "cjs":
        case "mjs":
        case "ts":
        case "cts":
        case "mts":
          return readJs(file);
      }
    }
    return switch (file.getName()) {
      case GraphQLConfigConstants.GRAPHQLCONFIG -> readJson(file);
      case GraphQLConfigConstants.GRAPHQL_RC -> readContentDependent(file);
      default -> throw new IllegalArgumentException("unknown config file format: " + file.getPath());
    };
  }

  private @Nullable Map<?, ?> readContentDependent(VirtualFile file) throws IOException {
    String text = loadText(file);
    if (text == null) return null;
    char firstChar = text.charAt(0);
    if (firstChar == '[' || firstChar == '{' || firstChar == '/') {
      return readJson(text);
    }
    else {
      return readYml(text);
    }
  }

  private @Nullable Map<?, ?> readJson(VirtualFile file) throws IOException {
    String text = loadText(file);
    if (text == null) return null;
    return readJson(text);
  }

  private @Nullable Map<?, ?> readJson(String text) {
    return new Gson().fromJson(text, Map.class);
  }

  private @Nullable Map<?, ?> readYml(VirtualFile file) throws IOException {
    String text = loadText(file);
    if (text == null) return null;
    return readYml(text);
  }

  private @Nullable Map<?, ?> readYml(String text) {
    Object result = new Yaml(new SafeConstructor(new LoaderOptions())).load(text);
    return result instanceof Map<?, ?> map ? map : null;
  }

  private @Nullable Map<?, ?> readJs(VirtualFile file) {
    GraphQLConfigCustomLoader loader = GraphQLConfigCustomLoader.forFile(file);
    if (loader == null) {
      String msg = "custom loader isn't found for " + file.getPath();
      LOG.warn(msg);
      throw new IllegalArgumentException(msg);
    }
    return loader.load(project, file);
  }

  private @Nullable String loadText(VirtualFile file) throws IOException {
    String text = ReadAction.compute(() -> VirtualFileUtil.loadText(file));
    return text.isBlank() ? null : text;
  }

  public static final class Result {
    private final @Nullable GraphQLRawConfig data;
    private final GraphQLConfigEvaluationStatus status;
    private final @Nullable Throwable error;

    public Result(@Nullable GraphQLRawConfig data, GraphQLConfigEvaluationStatus status) {
      this(data, status, null);
    }

    public Result(@Nullable GraphQLRawConfig data, GraphQLConfigEvaluationStatus status, @Nullable Throwable error) {
      this.data = data;
      this.status = status;
      this.error = error;
    }

    public @Nullable GraphQLRawConfig getData() {
      return data;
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
      if (!(o instanceof Result that)) {
        return false;
      }
      return Objects.equals(data, that.data) && status == that.status && Objects.equals(error, that.error);
    }

    @Override
    public int hashCode() {
      return Objects.hash(data, status, error);
    }

    @Override
    public String toString() {
      return "Result(data=" + data + ", status=" + status + ", error=" + error + ")";
    }
  }
}
