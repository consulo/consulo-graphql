package com.intellij.lang.jsgraphql.ide.editor;

import consulo.annotation.component.ExtensionImpl;
import consulo.fileTemplate.FileTemplateContributor;
import consulo.fileTemplate.FileTemplateRegistrator;

@ExtensionImpl
public final class GraphQLFileTemplateContributor implements FileTemplateContributor {
  @Override
  public void register(FileTemplateRegistrator registrator) {
    registrator.registerInternalTemplate("GraphQL File");
  }
}
