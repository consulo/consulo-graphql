package com.intellij.lang.jsgraphql.ide.config;

import com.intellij.lang.jsgraphql.ide.config.model.GraphQLConfig;
import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ExtensionAPI;
import consulo.project.Project;

import java.util.Collection;

@ExtensionAPI(ComponentScope.APPLICATION)
public interface GraphQLConfigContributor {
  Collection<GraphQLConfig> contributeConfigs(Project project);
}
