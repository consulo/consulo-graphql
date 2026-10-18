package com.intellij.lang.jsgraphql.ide.config;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class GraphQLConfigConstants {
  public static final String CONFIG_OVERRIDE_COMMENT_LEGACY = ".graphqlconfig=";
  public static final String CONFIG_OVERRIDE_COMMENT = "config=";
  public static final String CONFIG_OVERRIDE_PROJECT_SEP = "!";

  public static final String GRAPHQLCONFIG = ".graphqlconfig";
  public static final String GRAPHQLCONFIG_JSON = ".graphqlconfig.json";
  public static final String GRAPHQLCONFIG_YML = ".graphqlconfig.yml";
  public static final String GRAPHQLCONFIG_YAML = ".graphqlconfig.yaml";

  public static final Set<String> LEGACY_CONFIG_NAMES = Collections.unmodifiableSet(new LinkedHashSet<>(List.of(
    GRAPHQLCONFIG,
    GRAPHQLCONFIG_JSON,
    GRAPHQLCONFIG_YML,
    GRAPHQLCONFIG_YAML
  )));

  public static final String GRAPHQL_CONFIG_TS = "graphql.config.ts";
  public static final String GRAPHQL_CONFIG_CTS = "graphql.config.cts";
  public static final String GRAPHQL_CONFIG_MTS = "graphql.config.mts";
  public static final String GRAPHQL_CONFIG_JS = "graphql.config.js";
  public static final String GRAPHQL_CONFIG_CJS = "graphql.config.cjs";
  public static final String GRAPHQL_CONFIG_MJS = "graphql.config.mjs";

  public static final String GRAPHQL_CONFIG_JSON = "graphql.config.json";
  public static final String GRAPHQL_CONFIG_YAML = "graphql.config.yaml";
  public static final String GRAPHQL_CONFIG_YML = "graphql.config.yml";

  public static final String GRAPHQL_RC = ".graphqlrc";
  public static final String GRAPHQL_RC_TS = ".graphqlrc.ts";
  public static final String GRAPHQL_RC_CTS = ".graphqlrc.cts";
  public static final String GRAPHQL_RC_MTS = ".graphqlrc.mts";
  public static final String GRAPHQL_RC_JS = ".graphqlrc.js";
  public static final String GRAPHQL_RC_CJS = ".graphqlrc.cjs";
  public static final String GRAPHQL_RC_MJS = ".graphqlrc.mjs";

  public static final String GRAPHQL_RC_JSON = ".graphqlrc.json";
  public static final String GRAPHQL_RC_YAML = ".graphqlrc.yaml";
  public static final String GRAPHQL_RC_YML = ".graphqlrc.yml";

  public static final Set<String> MODERN_CONFIG_NAMES = Collections.unmodifiableSet(new LinkedHashSet<>(List.of(
    GRAPHQL_CONFIG_TS,
    GRAPHQL_CONFIG_CTS,
    GRAPHQL_CONFIG_MTS,
    GRAPHQL_CONFIG_JS,
    GRAPHQL_CONFIG_CJS,
    GRAPHQL_CONFIG_MJS,
    GRAPHQL_CONFIG_JSON,
    GRAPHQL_CONFIG_YAML,
    GRAPHQL_CONFIG_YML,
    //    "graphql.config.toml",
    GRAPHQL_RC,
    GRAPHQL_RC_TS,
    GRAPHQL_RC_CTS,
    GRAPHQL_RC_MTS,
    GRAPHQL_RC_JS,
    GRAPHQL_RC_CJS,
    GRAPHQL_RC_MJS,
    GRAPHQL_RC_JSON,
    GRAPHQL_RC_YAML,
    GRAPHQL_RC_YML
    //    ".graphqlrc.toml",
    //    "package.json",
  )));

  public static final Set<String> CONFIG_NAMES;

  static {
    LinkedHashSet<String> configNames = new LinkedHashSet<>();
    configNames.addAll(MODERN_CONFIG_NAMES);
    configNames.addAll(LEGACY_CONFIG_NAMES);
    CONFIG_NAMES = Collections.unmodifiableSet(configNames);
  }

  public static final Set<String> OPTIONAL_CONFIG_NAMES = Set.of("package.json");

  private GraphQLConfigConstants() {
  }
}
