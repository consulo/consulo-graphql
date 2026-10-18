package com.intellij.lang.jsgraphql.ide.config.loader;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class GraphQLRawConfig {
  public static final GraphQLRawConfig EMPTY = new GraphQLRawConfig();

  private final @Nullable List<GraphQLRawSchemaPointer> schema;
  private final @Nullable List<String> documents;
  private final @Nullable Map<String, @Nullable Object> extensions;
  private final @Nullable List<String> include;
  private final @Nullable List<String> exclude;
  private final @Nullable Map<String, GraphQLRawProjectConfig> projects;

  public GraphQLRawConfig() {
    this(null, null, null, null, null, null);
  }

  public GraphQLRawConfig(@Nullable List<GraphQLRawSchemaPointer> schema,
                          @Nullable List<String> documents,
                          @Nullable Map<String, @Nullable Object> extensions,
                          @Nullable List<String> include,
                          @Nullable List<String> exclude,
                          @Nullable Map<String, GraphQLRawProjectConfig> projects) {
    this.schema = schema;
    this.documents = documents;
    this.extensions = extensions;
    this.include = include;
    this.exclude = exclude;
    this.projects = projects;
  }

  public GraphQLRawConfig(GraphQLRawProjectConfig root, @Nullable Map<String, GraphQLRawProjectConfig> projects) {
    this(root.getSchema(), root.getDocuments(), root.getExtensions(), root.getInclude(), root.getExclude(), projects);
  }

  public @Nullable List<GraphQLRawSchemaPointer> getSchema() {
    return schema;
  }

  public @Nullable List<String> getDocuments() {
    return documents;
  }

  public @Nullable Map<String, @Nullable Object> getExtensions() {
    return extensions;
  }

  public @Nullable List<String> getInclude() {
    return include;
  }

  public @Nullable List<String> getExclude() {
    return exclude;
  }

  public @Nullable Map<String, GraphQLRawProjectConfig> getProjects() {
    return projects;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof GraphQLRawConfig that)) {
      return false;
    }
    return Objects.equals(schema, that.schema) &&
           Objects.equals(documents, that.documents) &&
           Objects.equals(extensions, that.extensions) &&
           Objects.equals(include, that.include) &&
           Objects.equals(exclude, that.exclude) &&
           Objects.equals(projects, that.projects);
  }

  @Override
  public int hashCode() {
    return Objects.hash(schema, documents, extensions, include, exclude, projects);
  }

  @Override
  public String toString() {
    return "GraphQLRawConfig(schema=" + schema +
           ", documents=" + documents +
           ", extensions=" + extensions +
           ", include=" + include +
           ", exclude=" + exclude +
           ", projects=" + projects + ")";
  }
}
