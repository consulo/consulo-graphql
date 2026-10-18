package com.intellij.lang.jsgraphql.ui;

import com.intellij.lang.jsgraphql.GraphQLSettings;
import com.intellij.lang.jsgraphql.ide.introspection.GraphQLSchemaCapabilitiesDetectionStrategy;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import com.intellij.lang.jsgraphql.schema.library.GraphQLLibraryManager;
import consulo.annotation.component.ExtensionImpl;
import consulo.application.Application;
import consulo.configurable.ConfigurationException;
import consulo.configurable.ProjectConfigurable;
import consulo.configurable.SimpleConfigurableByProperties;
import consulo.configurable.StandardConfigurableIds;
import consulo.disposer.Disposable;
import consulo.fileEditor.EditorNotifications;
import consulo.language.editor.DaemonCodeAnalyzer;
import consulo.localize.LocalizeValue;
import consulo.project.Project;
import consulo.ui.CheckBox;
import consulo.ui.ComboBox;
import consulo.ui.Component;
import consulo.ui.Label;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.ui.layout.DockLayout;
import consulo.ui.layout.LabeledLayout;
import consulo.ui.layout.VerticalLayout;
import jakarta.inject.Inject;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

@ExtensionImpl
public class GraphQLSettingsConfigurable extends SimpleConfigurableByProperties implements ProjectConfigurable {
  private static final String CONFIGURABLE_ID = "settings.jsgraphql";

  private final Project project;
  private final GraphQLSettings settings;
  private boolean shouldUpdateLibraries = false;

  @Inject
  public GraphQLSettingsConfigurable(Project project) {
    this.project = project;
    settings = GraphQLSettings.getSettings(project);
  }

  @RequiredUIAccess
  @Override
  protected void apply(LayoutWrapper component) throws ConfigurationException {
    shouldUpdateLibraries = false; // updated in the super.apply()

    super.apply(component);

    if (shouldUpdateLibraries) {
      Application.get().executeOnPooledThread(() -> {
        if (!project.isDisposed()) {
          GraphQLLibraryManager.getInstance(project).syncLibraries();
        }
      });
    }
    else {
      Application.get().invokeLater(() -> {
        DaemonCodeAnalyzer.getInstance(project).restart("GraphQLSettingsConfigurable.apply");
        EditorNotifications.getInstance(project).updateAllNotifications();
      }, project.getDisposed());
    }
  }

  @RequiredUIAccess
  @Override
  protected Component createLayout(PropertyBuilder propertyBuilder, Disposable uiDisposable) {
    VerticalLayout root = VerticalLayout.create();

    VerticalLayout introspection = VerticalLayout.create();
    CheckBox openEditorBox = CheckBox.create(GraphQLLocalize.graphqlSettingsIntrospectionOpenEditorLabel());
    propertyBuilder.add(openEditorBox, settings::isOpenEditorWithIntrospectionResult, settings::setOpenEditorWithIntrospectionResult);
    introspection.add(openEditorBox);

    ComboBox<GraphQLSchemaCapabilitiesDetectionStrategy> detectSchemaCapabilitiesBox =
      ComboBox.create(Arrays.asList(GraphQLSchemaCapabilitiesDetectionStrategy.values()));
    detectSchemaCapabilitiesBox.setTextRenderer(value -> value != null ? LocalizeValue.of(value.toString()) : LocalizeValue.empty());
    detectSchemaCapabilitiesBox.setToolTipText(GraphQLLocalize.advancedSettingGraphqlIntrospectionDetectSchemaCapabilitiesDescription());
    propertyBuilder.add(detectSchemaCapabilitiesBox, settings::getIntrospectionDetectSchemaCapabilities,
                        settings::setIntrospectionDetectSchemaCapabilities);
    introspection.add(DockLayout.create()
                        .left(Label.create(GraphQLLocalize.advancedSettingGraphqlIntrospectionDetectSchemaCapabilities()))
                        .right(detectSchemaCapabilitiesBox));

    CheckBox skipDefaultValuesBox = CheckBox.create(GraphQLLocalize.advancedSettingGraphqlIntrospectionSkipDefaultValues());
    skipDefaultValuesBox.setToolTipText(GraphQLLocalize.advancedSettingGraphqlIntrospectionSkipDefaultValuesDescription());
    propertyBuilder.add(skipDefaultValuesBox, settings::isIntrospectionSkipDefaultValues, settings::setIntrospectionSkipDefaultValues);
    introspection.add(skipDefaultValuesBox);

    CheckBox includeEmptyTypesBox = CheckBox.create(GraphQLLocalize.advancedSettingGraphqlIntrospectionIncludeEmptyTypes());
    propertyBuilder.add(includeEmptyTypesBox, settings::isIntrospectionIncludeEmptyTypes, settings::setIntrospectionIncludeEmptyTypes);
    introspection.add(includeEmptyTypesBox);
    root.add(LabeledLayout.create(GraphQLLocalize.graphqlSettingsIntrospection(), introspection));

    VerticalLayout frameworks = VerticalLayout.create();
    CheckBox relayBox = CheckBox.create(GraphQLLocalize.graphqlLibraryRelay());
    propertyBuilder.add(relayBox, settings::isRelaySupportEnabled,
                        updateLibraries(settings::isRelaySupportEnabled, settings::setRelaySupportEnabled));
    frameworks.add(relayBox);

    CheckBox federationBox = CheckBox.create(GraphQLLocalize.graphqlLibraryFederation());
    propertyBuilder.add(federationBox, settings::isFederationSupportEnabled,
                        updateLibraries(settings::isFederationSupportEnabled, settings::setFederationSupportEnabled));
    frameworks.add(federationBox);

    CheckBox apolloKotlinBox = CheckBox.create(GraphQLLocalize.graphqlLibraryApollokotlin());
    propertyBuilder.add(apolloKotlinBox, settings::isApolloKotlinSupportEnabled,
                        updateLibraries(settings::isApolloKotlinSupportEnabled, settings::setApolloKotlinSupportEnabled));
    frameworks.add(apolloKotlinBox);
    root.add(LabeledLayout.create(GraphQLLocalize.graphqlSettingsFrameworks(), frameworks));

    return root;
  }

  private Consumer<Boolean> updateLibraries(Supplier<Boolean> getter, Consumer<Boolean> setter) {
    return value -> {
      if (!Objects.equals(getter.get(), value)) {
        shouldUpdateLibraries = true;
      }
      setter.accept(value);
    };
  }

  @Override
  public String getId() {
    return CONFIGURABLE_ID;
  }

  @Override
  public @Nullable String getParentId() {
    return StandardConfigurableIds.EDITOR_GROUP;
  }

  @Override
  public LocalizeValue getDisplayName() {
    return GraphQLLocalize.graphql();
  }
}
