/*
 * Copyright (c) 2019-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.formatter;

import com.intellij.lang.jsgraphql.GraphQLConstants;
import com.intellij.lang.jsgraphql.GraphQLLanguage;
import consulo.annotation.component.ExtensionImpl;
import consulo.configurable.Configurable;
import consulo.language.Language;
import consulo.language.codeStyle.CodeStyleSettings;
import consulo.language.codeStyle.setting.IndentOptionsEditor;
import consulo.language.codeStyle.setting.LanguageCodeStyleSettingsProvider;
import consulo.language.codeStyle.ui.setting.CodeStyleAbstractConfigurable;
import consulo.language.codeStyle.ui.setting.CodeStyleAbstractPanel;
import consulo.language.codeStyle.ui.setting.TabbedLanguageCodeStylePanel;
import consulo.localize.LocalizeValue;
import org.jspecify.annotations.Nullable;

@ExtensionImpl
public final class GraphQLLanguageCodeStyleSettingsProvider extends LanguageCodeStyleSettingsProvider {

  private static final String SAMPLE = """
    query Hero($episode: Episode!, $withFriends: Boolean!) {
        hero(episode: $episode) {
            name
            ...HeroDetails
            acquaintances: friends @include(if: $withFriends) {
                name
            }
        }
    }""";

  @Override
  public Language getLanguage() {
    return GraphQLLanguage.INSTANCE;
  }

  @Override
  public @Nullable IndentOptionsEditor getIndentOptionsEditor() {
    return new IndentOptionsEditor();
  }

  @Override
  public String getCodeSample(SettingsType settingsType) {
    return SAMPLE;
  }

  @Override
  public Configurable createSettingsPage(CodeStyleSettings baseSettings,
                                         CodeStyleSettings modelSettings) {
    return new GraphQLCodeStyleConfigurable(baseSettings, modelSettings);
  }

  @Override
  public LocalizeValue getConfigurableDisplayName() {
    return GraphQLLanguage.INSTANCE.getDisplayName();
  }

  static class GraphQLCodeStyleConfigurable extends CodeStyleAbstractConfigurable {

    public GraphQLCodeStyleConfigurable(CodeStyleSettings settings, CodeStyleSettings cloneSettings) {
      super(settings, cloneSettings, LocalizeValue.of(GraphQLConstants.GraphQL));
    }

    @Override
    protected CodeStyleAbstractPanel createPanel(CodeStyleSettings settings) {
      return new GraphQLCodeStylePanel(getCurrentSettings(), settings);
    }
  }

  private static class GraphQLCodeStylePanel extends TabbedLanguageCodeStylePanel {

    protected GraphQLCodeStylePanel(CodeStyleSettings currentSettings, CodeStyleSettings settings) {
      super(GraphQLLanguage.INSTANCE, currentSettings, settings);
    }

    @Override
    protected void initTabs(CodeStyleSettings settings) {
      addIndentOptionsTab(settings);
    }
  }
}
