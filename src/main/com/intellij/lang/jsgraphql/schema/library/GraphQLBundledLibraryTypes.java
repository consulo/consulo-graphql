package com.intellij.lang.jsgraphql.schema.library;

import com.intellij.lang.jsgraphql.GraphQLSettings;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import consulo.project.Project;

public final class GraphQLBundledLibraryTypes {
  public static GraphQLLibraryDescriptor SPECIFICATION = new GraphQLLibraryDescriptor("SPECIFICATION", GraphQLLocalize.graphqlLibraryBuiltIn()) {
    @Override
    public boolean isEnabled(Project project) {
      return true;
    }
  };

  public static GraphQLLibraryDescriptor RELAY = new GraphQLLibraryDescriptor("RELAY", GraphQLLocalize.graphqlLibraryRelay()) {
    @Override
    public boolean isEnabled(Project project) {
      return GraphQLSettings.getSettings(project).isRelaySupportEnabled();
    }
  };

  public static GraphQLLibraryDescriptor FEDERATION = new GraphQLLibraryDescriptor("FEDERATION", GraphQLLocalize.graphqlLibraryFederation()) {
    @Override
    public boolean isEnabled(Project project) {
      return GraphQLSettings.getSettings(project).isFederationSupportEnabled();
    }
  };

  public static GraphQLLibraryDescriptor APOLLO_KOTLIN = new GraphQLLibraryDescriptor("APOLLO_KOTLIN", GraphQLLocalize.graphqlLibraryApollokotlin()) {
    @Override
    public boolean isEnabled(Project project) {
      return GraphQLSettings.getSettings(project).isApolloKotlinSupportEnabled();
    }
  };

  private GraphQLBundledLibraryTypes() {
  }
}
