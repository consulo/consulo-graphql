package com.intellij.lang.jsgraphql.ide.config.model;

import com.google.common.hash.Hashing;
import com.google.gson.Gson;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigUtil;
import com.intellij.lang.jsgraphql.ide.config.env.GraphQLEnvironmentSnapshot;
import com.intellij.lang.jsgraphql.ide.config.env.GraphQLExpandVariableContext;
import com.intellij.lang.jsgraphql.ide.config.loader.GraphQLRawSchemaPointer;
import com.intellij.lang.jsgraphql.ide.introspection.remote.GraphQLRemoteSchemasRegistry;
import consulo.logging.Logger;
import consulo.project.Project;
import consulo.util.io.FileUtil;
import consulo.util.io.URLUtil;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

public final class GraphQLSchemaPointer {
  private static final Logger LOG = Logger.getInstance(GraphQLSchemaPointer.class);

  private static final Pattern invalidPathCharsRegex = Pattern.compile("[{}$*,]");

  private final Project project;
  private final VirtualFile dir;
  private final GraphQLRawSchemaPointer rawData;
  private final boolean isLegacy;
  private final GraphQLEnvironmentSnapshot environment;

  private final String pattern;

  private final Map<String, @Nullable Object> headers;

  private final boolean isRemote;

  private final @Nullable String url;

  private final @Nullable String filePath;

  private final @Nullable String globPath;

  private final @Nullable String outputPath;

  public GraphQLSchemaPointer(Project project,
                              VirtualFile dir,
                              GraphQLRawSchemaPointer rawData,
                              boolean isLegacy,
                              GraphQLEnvironmentSnapshot environment) {
    this.project = project;
    this.dir = dir;
    this.rawData = rawData;
    this.isLegacy = isLegacy;
    this.environment = environment;

    String expandedPattern = GraphQLExpandVariableContext.expandVariables(rawData.getPattern(), getExpandContext());
    pattern = expandedPattern != null ? expandedPattern : rawData.getPattern();

    Map<String, @Nullable Object> parsedHeaders =
      GraphQLConfigUtil.parseMap(GraphQLExpandVariableContext.expandVariables(rawData.getHeaders(), getExpandContext()));
    headers = parsedHeaders != null ? parsedHeaders : Collections.emptyMap();

    isRemote = URLUtil.canContainUrl(pattern);

    url = isRemote ? pattern : null;

    filePath = URLUtil.canContainUrl(pattern) || invalidPathCharsRegex.matcher(pattern).find() ? null : pattern;

    globPath = URLUtil.canContainUrl(pattern) || pattern.contains("$") ? null : pattern;

    if (isRemote) {
      outputPath = createPathForRemote(this);
    }
    else if (filePath != null) {
      outputPath = createPathForLocal(this);
    }
    else {
      outputPath = null;
    }
  }

  public VirtualFile getDir() {
    return dir;
  }

  public GraphQLRawSchemaPointer getRawData() {
    return rawData;
  }

  public boolean isLegacy() {
    return isLegacy;
  }

  public GraphQLEnvironmentSnapshot getEnvironment() {
    return environment;
  }

  public String getPattern() {
    return pattern;
  }

  public Map<String, @Nullable Object> getHeaders() {
    return headers;
  }

  public boolean isRemote() {
    return isRemote;
  }

  public @Nullable String getUrl() {
    return url;
  }

  public @Nullable String getFilePath() {
    return filePath;
  }

  public @Nullable String getGlobPath() {
    return globPath;
  }

  public @Nullable String getOutputPath() {
    return outputPath;
  }

  private GraphQLExpandVariableContext getExpandContext() {
    return new GraphQLExpandVariableContext(project, dir, isLegacy, environment);
  }

  public static @Nullable String createPathForLocal(GraphQLSchemaPointer pointer) {
    String filePath = pointer.getFilePath();
    return filePath != null ? resolvePath(filePath, pointer.getDir()) : null;
  }

  public static @Nullable String createPathForLocal(String rawPattern, VirtualFile dir) {
    if (!URLUtil.canContainUrl(rawPattern) && !invalidPathCharsRegex.matcher(rawPattern).find()) {
      return resolvePath(rawPattern, dir);
    }
    return null;
  }

  private static String resolvePath(String path, VirtualFile dir) {
    return FileUtil.toCanonicalPath(FileUtil.isAbsolute(path) ? path : FileUtil.join(dir.getPath(), path));
  }

  public static @Nullable String createPathForRemote(GraphQLSchemaPointer pointer) {
    String fileName = createFileNameForRemote(pointer);
    return fileName != null
           ? FileUtil.toCanonicalPath(FileUtil.join(GraphQLRemoteSchemasRegistry.getRemoteSchemasDirPath(), fileName))
           : null;
  }

  @SuppressWarnings("UnstableApiUsage")
  public static @Nullable String createFileNameForRemote(GraphQLSchemaPointer pointer) {
    String url = pointer.getUrl();
    if (url == null) return null;
    String headers;
    try {
      headers = new Gson().toJson(pointer.getHeaders());
    }
    catch (Exception e) {
      LOG.warn(e);
      headers = "";
    }

    String name = Hashing.sha256().newHasher()
      .putString(url, StandardCharsets.UTF_8)
      .putString(headers, StandardCharsets.UTF_8)
      .putString(FileUtil.toSystemIndependentName(pointer.getDir().getPath()), StandardCharsets.UTF_8)
      .hash()
      .toString();

    return name + ".graphql";
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof GraphQLSchemaPointer that)) {
      return false;
    }
    return isLegacy == that.isLegacy &&
           project.equals(that.project) &&
           dir.equals(that.dir) &&
           rawData.equals(that.rawData) &&
           environment.equals(that.environment);
  }

  @Override
  public int hashCode() {
    return Objects.hash(project, dir, rawData, isLegacy, environment);
  }

  @Override
  public String toString() {
    return "GraphQLSchemaPointer(project=" + project +
           ", dir=" + dir +
           ", rawData=" + rawData +
           ", isLegacy=" + isLegacy +
           ", environment=" + environment + ")";
  }
}
