package com.intellij.lang.jsgraphql.ide.config.loader;

public final class GraphQLConfigKeys {
  public static final String SCHEMA = "schema";
  public static final String DOCUMENTS = "documents";
  public static final String PROJECTS = "projects";
  public static final String EXTENSIONS = "extensions";
  public static final String INCLUDE = "include";
  public static final String EXCLUDE = "exclude";

  public static final String LEGACY_SCHEMA_PATH = "schemaPath";
  public static final String LEGACY_INCLUDES = "includes";
  public static final String LEGACY_EXCLUDES = "excludes";
  public static final String LEGACY_EXTENSIONS = EXTENSIONS;

  public static final String HEADERS = "headers";
  public static final String INTROSPECT = "introspect";

  public static final String EXTENSION_ENDPOINTS = "endpoints";
  public static final String EXTENSION_ENDPOINT_URL = "url";

  private GraphQLConfigKeys() {
  }
}
