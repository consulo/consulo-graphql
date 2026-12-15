package com.intellij.lang.jsgraphql.ide.introspection.source;

import consulo.navigation.NavigationRunner;
import com.google.gson.JsonSyntaxException;
import com.intellij.json.JsonFileType;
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
public class GraphQLGeneratedSourcesEditorNotificationProvider implements EditorNotificationProvider {
  private static final Key<Boolean> HIDE_ERROR_KEY = Key.create("graphql.show.sdl.generation.error");

  private final Project myProject;

  @Inject
  public GraphQLGeneratedSourcesEditorNotificationProvider(Project project) {
    myProject = project;
  }

  @Override
  public String getId() {
    return "graphql-generated-sources";
  }

  @RequiredReadAction
  @Override
  public @Nullable EditorNotificationBuilder buildNotification(VirtualFile file,
                                                               FileEditor fileEditor,
                                                               Supplier<EditorNotificationBuilder> builderFactory) {
    if (file.getFileType() != JsonFileType.INSTANCE || Boolean.TRUE.equals(fileEditor.getUserData(HIDE_ERROR_KEY))) {
      return null;
    }
    Throwable error = GraphQLGeneratedSourcesManager.getInstance(myProject).getErrorForSource(file);
    if (error == null) {
      return null;
    }

    EditorNotificationBuilder builder = builderFactory.get();
    builder.withType(NotificationType.ERROR);
    builder.withText(error instanceof JsonSyntaxException
                     ? GraphQLLocalize.graphqlNotificationSdlGenerationSyntaxErrorText()
                     : GraphQLLocalize.graphqlNotificationSdlGenerationErrorText());
    builder.withIcon(GraphQLIcons.FILE);
    builder.withAction(GraphQLLocalize.graphqlNotificationSdlGenerationStackTraceAction(), event -> {
      String stackTrace = ExceptionUtil.getThrowableText(error);
      PsiFile stackTraceFile = PsiFileFactory.getInstance(myProject)
        .createFileFromText("sdl-generation-error.txt", PlainTextLanguage.INSTANCE, stackTrace);
      NavigationRunner.navigate(myProject, OpenFileDescriptorFactory.getInstance(myProject).newBuilder(stackTraceFile.getVirtualFile()).build(), true);
    });
    builder.withAction(GraphQLLocalize.graphqlNotificationSdlGenerationHideNotificationAction(), event -> {
      fileEditor.putUserData(HIDE_ERROR_KEY, true);
      EditorNotifications.getInstance(myProject).updateNotifications(file);
    });
    return builder;
  }
}
