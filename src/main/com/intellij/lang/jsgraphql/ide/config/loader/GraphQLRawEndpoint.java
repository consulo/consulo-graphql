package com.intellij.lang.jsgraphql.ide.config.loader;

import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;

public final class GraphQLRawEndpoint {
  private final @Nullable String name;
  private final @Nullable String url;
  private final Map<String, @Nullable Object> headers;
  private final @Nullable Boolean introspect;

  public GraphQLRawEndpoint() {
    this(null);
  }

  public GraphQLRawEndpoint(@Nullable String name) {
    this(name, null);
  }

  public GraphQLRawEndpoint(@Nullable String name, @Nullable String url) {
    this(name, url, Collections.emptyMap());
  }

  public GraphQLRawEndpoint(@Nullable String name, @Nullable String url, Map<String, @Nullable Object> headers) {
    this(name, url, headers, false);
  }

  public GraphQLRawEndpoint(@Nullable String name,
                            @Nullable String url,
                            Map<String, @Nullable Object> headers,
                            @Nullable Boolean introspect) {
    this.name = name;
    this.url = url;
    this.headers = headers;
    this.introspect = introspect;
  }

  public @Nullable String getName() {
    return name;
  }

  public @Nullable String getUrl() {
    return url;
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
    if (!(o instanceof GraphQLRawEndpoint that)) {
      return false;
    }
    return Objects.equals(name, that.name) &&
           Objects.equals(url, that.url) &&
           headers.equals(that.headers) &&
           Objects.equals(introspect, that.introspect);
  }

  @Override
  public int hashCode() {
    return Objects.hash(name, url, headers, introspect);
  }

  @Override
  public String toString() {
    return "GraphQLRawEndpoint(name=" + name + ", url=" + url + ", headers=" + headers + ", introspect=" + introspect + ")";
  }
}
