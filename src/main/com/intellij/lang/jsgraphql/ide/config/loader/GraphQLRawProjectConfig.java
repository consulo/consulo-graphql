package com.intellij.lang.jsgraphql.ide.config.loader;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class GraphQLRawProjectConfig {
  public static final GraphQLRawProjectConfig EMPTY = new GraphQLRawProjectConfig();

  private final @Nullable List<GraphQLRawSchemaPointer> schema;
  private final @Nullable List<String> documents;
  private final @Nullable Map<String, @Nullable Object> extensions;
  private final @Nullable List<String> include;
  private final @Nullable List<String> exclude;

  public GraphQLRawProjectConfig() {
    this(null, null, null, null, null);
  }

  public GraphQLRawProjectConfig(@Nullable List<GraphQLRawSchemaPointer> schema,
                                 @Nullable List<String> documents,
                                 @Nullable Map<String, @Nullable Object> extensions,
                                 @Nullable List<String> include,
                                 @Nullable List<String> exclude) {
    this.schema = schema;
    this.documents = documents;
    this.extensions = extensions;
    this.include = include;
    this.exclude = exclude;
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

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof GraphQLRawProjectConfig that)) {
      return false;
    }
    return Objects.equals(schema, that.schema) &&
           Objects.equals(documents, that.documents) &&
           Objects.equals(extensions, that.extensions) &&
           Objects.equals(include, that.include) &&
           Objects.equals(exclude, that.exclude);
  }

  @Override
  public int hashCode() {
    return Objects.hash(schema, documents, extensions, include, exclude);
  }

  @Override
  public String toString() {
    return "GraphQLRawProjectConfig(schema=" + schema +
           ", documents=" + documents +
           ", extensions=" + extensions +
           ", include=" + include +
           ", exclude=" + exclude + ")";
  }
}
