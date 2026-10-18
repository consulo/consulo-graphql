package com.intellij.lang.jsgraphql.ide.config.model;

import org.jspecify.annotations.Nullable;

import java.util.Objects;

public final class GraphQLConfigCertificate {
  private @Nullable String path;
  private Encoding format;

  public GraphQLConfigCertificate() {
    this(null, Encoding.PEM);
  }

  public GraphQLConfigCertificate(@Nullable String path, Encoding format) {
    this.path = path;
    this.format = format;
  }

  public @Nullable String getPath() {
    return path;
  }

  public void setPath(@Nullable String path) {
    this.path = path;
  }

  public Encoding getFormat() {
    return format;
  }

  public void setFormat(Encoding format) {
    this.format = format;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof GraphQLConfigCertificate that)) {
      return false;
    }
    return Objects.equals(path, that.path) && format == that.format;
  }

  @Override
  public int hashCode() {
    return Objects.hash(path, format);
  }

  @Override
  public String toString() {
    return "GraphQLConfigCertificate(path=" + path + ", format=" + format + ")";
  }

  public enum Encoding {
    PEM
  }
}
