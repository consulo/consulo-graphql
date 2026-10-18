/*
 * Copyright (c) 2019-present, Jim Kynde Meyer
 * All rights reserved.
 *
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.injection;

import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ExtensionAPI;
import consulo.application.Application;
import consulo.virtualFileSystem.fileType.FileType;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Contributor that enables the plugin to locate GraphQL in additional file types such as JavaScript
 */
@ExtensionAPI(ComponentScope.APPLICATION)
public interface GraphQLFileTypeContributor {
  static Collection<FileType> getAllFileTypes() {
    Set<FileType> fileTypes = new LinkedHashSet<>();
    Application.get().getExtensionPoint(GraphQLFileTypeContributor.class).forEach(contributor -> fileTypes.addAll(contributor.getFileTypes()));
    return fileTypes;
  }

  /**
   * A list of additional file types that the plugin should process to locate GraphQL in a project
   */
  Collection<FileType> getFileTypes();
}
