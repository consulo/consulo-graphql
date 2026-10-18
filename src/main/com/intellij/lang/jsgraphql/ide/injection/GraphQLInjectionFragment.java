package com.intellij.lang.jsgraphql.ide.injection;

import consulo.document.util.TextRange;
import org.jspecify.annotations.Nullable;

import java.util.Objects;

public final class GraphQLInjectionFragment {
  private final @Nullable String prefix;
  private final @Nullable String suffix;
  private final TextRange range;

  public GraphQLInjectionFragment(@Nullable String prefix, @Nullable String suffix, TextRange range) {
    this.prefix = prefix;
    this.suffix = suffix;
    this.range = range;
  }

  public @Nullable String getPrefix() {
    return prefix;
  }

  public @Nullable String getSuffix() {
    return suffix;
  }

  public TextRange getRange() {
    return range;
  }

  @Override
  public boolean equals(@Nullable Object o) {
    if (this == o) return true;
    if (!(o instanceof GraphQLInjectionFragment that)) return false;
    return Objects.equals(prefix, that.prefix) && Objects.equals(suffix, that.suffix) && range.equals(that.range);
  }

  @Override
  public int hashCode() {
    return Objects.hash(prefix, suffix, range);
  }

  @Override
  public String toString() {
    return "GraphQLInjectionFragment(prefix=" + prefix + ", suffix=" + suffix + ", range=" + range + ")";
  }
}
