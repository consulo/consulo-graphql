package com.intellij.lang.jsgraphql.ide.config.env;

import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.TopicAPI;

@TopicAPI(ComponentScope.PROJECT)
public interface GraphQLConfigEnvironmentListener {
  void onEnvironmentChanged();
}
