package com.intellij.lang.jsgraphql;

import com.intellij.json.JsonFileType;
import consulo.annotation.component.ExtensionImpl;
import consulo.virtualFileSystem.fileType.FileTypeConsumer;
import consulo.virtualFileSystem.fileType.FileTypeFactory;

@ExtensionImpl
public final class GraphQLFileTypeFactory extends FileTypeFactory {
  @Override
  public void createFileTypes(FileTypeConsumer consumer) {
    consumer.consume(GraphQLFileType.INSTANCE, "gql;graphql;graphqls");
    consumer.consume(JsonFileType.INSTANCE, "graphqlconfig;graphqlrc");
  }
}
