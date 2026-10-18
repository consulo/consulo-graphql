package com.intellij.lang.jsgraphql.ide.introspection;

public enum GraphQLSchemaCapabilitiesDetectionStrategy {
  ADAPTIVE("Adaptive"),
  LATEST("Latest"),
  LEGACY("Legacy");

  private final String myDisplayName;

  GraphQLSchemaCapabilitiesDetectionStrategy(String displayName) {
    myDisplayName = displayName;
  }

  @Override
  public String toString() {
    return myDisplayName;
  }
}
