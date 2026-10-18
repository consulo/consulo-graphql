/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.startup;

import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigProvider;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigWatcher;
import com.intellij.lang.jsgraphql.ide.config.env.GraphQLConfigEnvironment;
import com.intellij.lang.jsgraphql.ide.introspection.source.GraphQLGeneratedSourcesUpdater;
import com.intellij.lang.jsgraphql.schema.GraphQLSchemaContentTracker;
import com.intellij.lang.jsgraphql.schema.library.GraphQLLibraryManager;
import com.intellij.lang.jsgraphql.ui.GraphQLUIProjectService;
import consulo.annotation.component.ExtensionImpl;
import consulo.application.Application;
import consulo.application.dumb.DumbAware;
import consulo.project.Project;
import consulo.project.startup.PostStartupActivity;
import consulo.ui.UIAccess;

@ExtensionImpl
public class GraphQLStartupActivity implements PostStartupActivity, DumbAware {
  @Override
  public void runActivity(Project project, UIAccess uiAccess) {
    // init mandatory services
    project.getInstance(GraphQLSchemaContentTracker.class);
    project.getInstance(GraphQLConfigWatcher.class);
    project.getInstance(GraphQLGeneratedSourcesUpdater.class);
    project.getInstance(GraphQLConfigEnvironment.class);

    GraphQLConfigProvider configProvider = project.getInstance(GraphQLConfigProvider.class);
    GraphQLLibraryManager libraryManager = GraphQLLibraryManager.getInstance(project);

    if (!Application.get().isUnitTestMode()) {
      configProvider.scheduleConfigurationReload();
      libraryManager.syncLibraries();
    }

    if (!Application.get().isHeadlessEnvironment()) {
      project.getInstance(GraphQLUIProjectService.class).projectOpened();
    }
  }
}
