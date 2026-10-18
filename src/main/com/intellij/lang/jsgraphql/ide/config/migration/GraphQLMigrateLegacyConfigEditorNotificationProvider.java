package com.intellij.lang.jsgraphql.ide.config.migration;

import com.intellij.lang.jsgraphql.icons.GraphQLIcons;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigConstants;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import consulo.annotation.access.RequiredReadAction;
import consulo.annotation.component.ExtensionImpl;
import consulo.fileEditor.EditorNotificationBuilder;
import consulo.fileEditor.EditorNotificationProvider;
import consulo.fileEditor.FileEditor;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

import java.util.function.Supplier;

@ExtensionImpl
public final class GraphQLMigrateLegacyConfigEditorNotificationProvider implements EditorNotificationProvider {
  @Override
  public String getId() {
    return "graphql-migrate-legacy-config";
  }

  @RequiredReadAction
  @Override
  public @Nullable EditorNotificationBuilder buildNotification(VirtualFile file,
                                                               FileEditor fileEditor,
                                                               Supplier<EditorNotificationBuilder> builderFactory) {
    if (!GraphQLConfigConstants.GRAPHQLCONFIG.equals(file.getName())) return null;

    EditorNotificationBuilder builder = builderFactory.get();
    builder.withText(GraphQLLocalize.graphqlNotificationMigrateConfigText());
    builder.withIcon(GraphQLIcons.FILE);
    builder.withAction(
      GraphQLLocalize.graphqlNotificationMigrateConfigAction(),
      GraphQLMigrateLegacyConfigAction.ACTION_ID
    );
    return builder;
  }
}
