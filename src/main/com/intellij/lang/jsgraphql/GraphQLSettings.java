/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql;

import com.intellij.lang.jsgraphql.ide.introspection.GraphQLSchemaCapabilitiesDetectionStrategy;
import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ServiceAPI;
import consulo.annotation.component.ServiceImpl;
import consulo.component.persist.PersistentStateComponent;
import consulo.component.persist.State;
import consulo.component.persist.Storage;
import consulo.project.Project;
import jakarta.inject.Singleton;

/**
 * Project-wide GraphQL settings persisted in the .idea folder as graphql-settings.xml
 */
@ServiceAPI(ComponentScope.PROJECT)
@ServiceImpl
@Singleton
@State(name = "GraphQLSettings", storages = @Storage("graphql-settings.xml"))
public final class GraphQLSettings implements PersistentStateComponent<GraphQLSettings.GraphQLSettingsState> {

  private GraphQLSettingsState state = new GraphQLSettingsState();

  @Override
  public GraphQLSettingsState getState() {
    return state;
  }

  @Override
  public void loadState(GraphQLSettingsState newState) {
    state = newState;
  }

  /* Introspection */

  public boolean isOpenEditorWithIntrospectionResult() {
    return state.openEditorWithIntrospectionResult;
  }

  public void setOpenEditorWithIntrospectionResult(boolean openEditorWithIntrospectionResult) {
    state.openEditorWithIntrospectionResult = openEditorWithIntrospectionResult;
  }

  public GraphQLSchemaCapabilitiesDetectionStrategy getIntrospectionDetectSchemaCapabilities() {
    return state.introspectionDetectSchemaCapabilities;
  }

  public void setIntrospectionDetectSchemaCapabilities(GraphQLSchemaCapabilitiesDetectionStrategy introspectionDetectSchemaCapabilities) {
    state.introspectionDetectSchemaCapabilities = introspectionDetectSchemaCapabilities;
  }

  public boolean isIntrospectionSkipDefaultValues() {
    return state.introspectionSkipDefaultValues;
  }

  public void setIntrospectionSkipDefaultValues(boolean introspectionSkipDefaultValues) {
    state.introspectionSkipDefaultValues = introspectionSkipDefaultValues;
  }

  public boolean isIntrospectionIncludeEmptyTypes() {
    return state.introspectionIncludeEmptyTypes;
  }

  public void setIntrospectionIncludeEmptyTypes(boolean introspectionIncludeEmptyTypes) {
    state.introspectionIncludeEmptyTypes = introspectionIncludeEmptyTypes;
  }

  /* Frameworks */

  public boolean isRelaySupportEnabled() {
    return state.enableRelayModernFrameworkSupport;
  }

  public void setRelaySupportEnabled(boolean enableRelayModernFrameworkSupport) {
    state.enableRelayModernFrameworkSupport = enableRelayModernFrameworkSupport;
  }

  public boolean isFederationSupportEnabled() {
    return state.enableFederationSupport;
  }

  public void setFederationSupportEnabled(boolean enableFederationSupport) {
    state.enableFederationSupport = enableFederationSupport;
  }

  public boolean isApolloKotlinSupportEnabled() {
    return state.enableApolloKotlinSupport;
  }

  public void setApolloKotlinSupportEnabled(boolean enableApolloKotlinSupport) {
    state.enableApolloKotlinSupport = enableApolloKotlinSupport;
  }

  public static class GraphQLSettingsState {
    public boolean openEditorWithIntrospectionResult = true;
    public GraphQLSchemaCapabilitiesDetectionStrategy introspectionDetectSchemaCapabilities = GraphQLSchemaCapabilitiesDetectionStrategy.ADAPTIVE;
    public boolean introspectionSkipDefaultValues = false;
    public boolean introspectionIncludeEmptyTypes = true;

    public boolean enableRelayModernFrameworkSupport = false;
    public boolean enableFederationSupport = false;
    public boolean enableApolloKotlinSupport = false;
  }

  public static GraphQLSettings getSettings(Project project) {
    return project.getInstance(GraphQLSettings.class);
  }
}
