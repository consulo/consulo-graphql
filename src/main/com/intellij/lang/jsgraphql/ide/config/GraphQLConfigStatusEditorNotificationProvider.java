package com.intellij.lang.jsgraphql.ide.config;

import consulo.navigation.NavigationRunner;
import com.intellij.lang.jsgraphql.icons.GraphQLIcons;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import consulo.annotation.access.RequiredReadAction;
import consulo.annotation.component.ExtensionImpl;
import consulo.fileEditor.EditorNotificationBuilder;
import consulo.fileEditor.EditorNotificationProvider;
import consulo.fileEditor.EditorNotifications;
import consulo.fileEditor.FileEditor;
import consulo.language.plain.PlainTextLanguage;
import consulo.language.psi.PsiFile;
import consulo.language.psi.PsiFileFactory;
import consulo.navigation.OpenFileDescriptorFactory;
import consulo.project.Project;
import consulo.ui.NotificationType;
import consulo.util.dataholder.Key;
import consulo.util.lang.ExceptionUtil;
import consulo.virtualFileSystem.VirtualFile;
import jakarta.inject.Inject;
import org.jspecify.annotations.Nullable;

import java.util.function.Supplier;

@ExtensionImpl
public final class GraphQLConfigStatusEditorNotificationProvider implements EditorNotificationProvider {
  private static final Key<Long> RELOAD_TIMESTAMP_KEY = Key.create("graphql.editor.notification.reload.timestamp");

  private final Project project;

  @Inject
  public GraphQLConfigStatusEditorNotificationProvider(Project project) {
    this.project = project;
  }

  @Override
  public String getId() {
    return "graphql-config-status";
  }

  @RequiredReadAction
  @Override
  public @Nullable EditorNotificationBuilder buildNotification(VirtualFile file,
                                                               FileEditor fileEditor,
                                                               Supplier<EditorNotificationBuilder> builderFactory) {
    if (!GraphQLConfigConstants.CONFIG_NAMES.contains(file.getName())) return null;

    GraphQLConfigProvider provider = GraphQLConfigProvider.getInstance(project);
    GraphQLConfigProvider.ConfigEvaluationState state = provider.getConfigEvaluationState(file);
    if (state == null) return null;
    Long reloadTimestamp = fileEditor.getUserData(RELOAD_TIMESTAMP_KEY);
    if (state.getStatus() != GraphQLConfigEvaluationStatus.ERROR ||
        reloadTimestamp != null && reloadTimestamp == provider.getModificationCount()
    ) {
      return null;
    }

    fileEditor.putUserData(RELOAD_TIMESTAMP_KEY, null);
    EditorNotificationBuilder builder = builderFactory.get();
    builder.withType(NotificationType.ERROR);
    builder.withText(GraphQLLocalize.graphqlConfigEvaluationError());
    builder.withIcon(GraphQLIcons.FILE);
    Throwable error = state.getError();
    Throwable cause = error != null ? error.getCause() : null;
    if (cause != null) {
      builder.withAction(GraphQLLocalize.graphqlNotificationSdlGenerationStackTraceAction(), event -> {
        String stackTrace = ExceptionUtil.getThrowableText(cause);
        PsiFile stackTraceFile = PsiFileFactory.getInstance(project)
          .createFileFromText("config-error.txt", PlainTextLanguage.INSTANCE, stackTrace);
        NavigationRunner.navigate(project, OpenFileDescriptorFactory.getInstance(project).newBuilder(stackTraceFile.getVirtualFile()).build(), true);
      });
    }
    builder.withAction(GraphQLLocalize.graphqlConfigReload(), event -> {
      fileEditor.putUserData(RELOAD_TIMESTAMP_KEY, provider.getModificationCount());
      provider.invalidate(file);
      EditorNotifications.getInstance(project).updateNotifications(file);
    });
    return builder;
  }
}
