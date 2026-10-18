package com.intellij.graphql.javascript.injection;

import com.intellij.lang.jsgraphql.ide.injection.GraphQLFileTypeContributor;
import consulo.annotation.component.ExtensionImpl;
import consulo.javascript.ecmascript.lang.EcmaScriptFileType;
import consulo.javascript.jsx.language.JSXFileType;
import consulo.javascript.language.JavaScriptFileType;
import consulo.typescript.TypeScriptFileType;
import consulo.virtualFileSystem.fileType.FileType;

import java.util.Collection;
import java.util.List;

@ExtensionImpl
public final class GraphQLJavaScriptFileTypeContributor implements GraphQLFileTypeContributor {
  @Override
  public Collection<FileType> getFileTypes() {
    return List.of(JavaScriptFileType.INSTANCE, EcmaScriptFileType.INSTANCE, JSXFileType.INSTANCE, TypeScriptFileType.INSTANCE);
  }
}
