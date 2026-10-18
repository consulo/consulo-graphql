package com.intellij.lang.jsgraphql.ide.formatter;

import com.intellij.lang.jsgraphql.GraphQLLanguage;
import consulo.annotation.component.ExtensionImpl;
import consulo.configurable.Configurable;
import consulo.language.Language;
import consulo.language.codeStyle.CodeStyleSettings;
import consulo.language.codeStyle.setting.CodeStyleSettingsProvider;
import consulo.localize.LocalizeValue;

@ExtensionImpl
public final class GraphQLCodeStyleSettingsProvider extends CodeStyleSettingsProvider {
  @Override
  public LocalizeValue getConfigurableDisplayName() {
    return GraphQLLanguage.INSTANCE.getDisplayName();
  }

  @Override
  public Configurable createSettingsPage(CodeStyleSettings settings, CodeStyleSettings originalSettings) {
    return new GraphQLLanguageCodeStyleSettingsProvider.GraphQLCodeStyleConfigurable(settings, originalSettings);
  }

  @Override
  public Language getLanguage() {
    return GraphQLLanguage.INSTANCE;
  }
}
