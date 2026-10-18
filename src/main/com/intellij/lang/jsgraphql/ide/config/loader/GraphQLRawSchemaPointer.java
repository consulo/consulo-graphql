package com.intellij.lang.jsgraphql.ide.config.loader;

import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;

public final class GraphQLRawSchemaPointer {
  private final String pattern;
  private final Map<String, @Nullable Object> headers;
  private final @Nullable Boolean introspect;

  public GraphQLRawSchemaPointer(String pattern) {
    this(pattern, Collections.emptyMap());
  }

  public GraphQLRawSchemaPointer(String pattern, Map<String, @Nullable Object> headers) {
    this(pattern, headers, false);
  }

  public GraphQLRawSchemaPointer(String pattern, Map<String, @Nullable Object> headers, @Nullable Boolean introspect) {
    this.pattern = pattern;
    this.headers = headers;
    this.introspect = introspect;
  }

  public String getPattern() {
    return pattern;
  }

  public Map<String, @Nullable Object> getHeaders() {
    return headers;
  }

  public @Nullable Boolean getIntrospect() {
    return introspect;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof GraphQLRawSchemaPointer that)) {
      return false;
    }
    return pattern.equals(that.pattern) && headers.equals(that.headers) && Objects.equals(introspect, that.introspect);
  }

  @Override
  public int hashCode() {
    return Objects.hash(pattern, headers, introspect);
  }

  @Override
  public String toString() {
    return "GraphQLRawSchemaPointer(pattern=" + pattern + ", headers=" + headers + ", introspect=" + introspect + ")";
  }
}
