package com.intellij.lang.jsgraphql.ide.notifications;

import consulo.navigation.NavigationRunner;
import com.intellij.lang.jsgraphql.GraphQLConstants;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLConfigEndpoint;
import com.intellij.lang.jsgraphql.ide.introspection.GraphQLIntrospectionService;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import com.intellij.lang.jsgraphql.types.GraphQLException;
import com.intellij.lang.jsgraphql.ui.GraphQLUIProjectService;
import consulo.fileEditor.FileEditorManager;
import consulo.language.plain.PlainTextLanguage;
import consulo.language.psi.PsiFile;
import consulo.language.psi.PsiFileFactory;
import consulo.localize.LocalizeValue;
import consulo.logging.Logger;
import consulo.navigation.OpenFileDescriptorFactory;
import consulo.project.Project;
import consulo.project.ui.notification.Notification;
import consulo.project.ui.notification.NotificationAction;
import consulo.project.ui.notification.NotificationGroup;
import consulo.project.ui.notification.NotificationService;
import consulo.project.ui.notification.NotificationType;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.ui.ex.action.AnActionEvent;
import consulo.util.lang.StringUtil;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

import javax.net.ssl.SSLException;

public final class GraphQLNotificationUtil {
  private static final Logger LOG = Logger.getInstance(GraphQLNotificationUtil.class);

  public static final String GRAPHQL_NOTIFICATION_GROUP_ID = GraphQLConstants.GraphQL;

  public static final NotificationGroup NOTIFICATION_GROUP =
    NotificationGroup.balloonGroup(GRAPHQL_NOTIFICATION_GROUP_ID, GraphQLLocalize.graphql());

  private GraphQLNotificationUtil() {
  }

  public static void showInvalidConfigurationNotification(
    String message,
    @Nullable VirtualFile configFile,
    Project project
  ) {
    showInvalidConfigurationNotification(LocalizeValue.of(message), configFile, project);
  }

  public static void showInvalidConfigurationNotification(
    LocalizeValue message,
    @Nullable VirtualFile configFile,
    Project project
  ) {
    Notification notification = NotificationService.getInstance()
      .newOfType(NOTIFICATION_GROUP, NotificationType.WARNING)
      .title(GraphQLLocalize.graphqlNotificationInvalidConfigFile())
      .content(message)
      .create();
    if (configFile != null) {
      notification.addAction(
        new NotificationAction(GraphQLLocalize.graphqlNotificationOpenFile(configFile.getName())) {
          @RequiredUIAccess
          @Override
          public void actionPerformed(AnActionEvent e, Notification notification) {
            FileEditorManager.getInstance(project).openFileAsync(configFile, true);
          }
        });
    }
    notification.notify(null);
  }

  public static void addRetryQueryAction(Notification notification, Runnable runnable) {
    notification.addAction(new NotificationAction(GraphQLLocalize.graphqlNotificationRetry()) {
      @RequiredUIAccess
      @Override
      public void actionPerformed(AnActionEvent e, Notification notification) {
        notification.expire();
        runnable.run();
      }
    });
  }

  public static void addShowQueryErrorDetailsAction(Project project, Notification notification, Exception exception) {
    notification.addAction(new NotificationAction(GraphQLLocalize.graphqlNotificationShowQueryErrorDetailsAction()) {
      @RequiredUIAccess
      @Override
      public void actionPerformed(AnActionEvent e, Notification notification) {
        String errorText = formatExceptionMessage(exception);
        PsiFile file = PsiFileFactory.getInstance(project)
          .createFileFromText("query-error.txt", PlainTextLanguage.INSTANCE, errorText);
        VirtualFile virtualFile = file.getVirtualFile();
        if (virtualFile != null) {
          NavigationRunner.navigate(project, OpenFileDescriptorFactory.getInstance(project).newBuilder(virtualFile).build(), true);
        }
      }
    });
  }

  public static void notifyAboutPossiblyInvalidIntrospectionSchema(Notification notification, Exception e) {
    if (e instanceof GraphQLException) {
      notification.setContent(GraphQLLocalize.graphqlNotificationIntrospectionSpecErrorBody());
    }
  }

  public static void handleGenericRequestError(
    Project project,
    String url,
    Exception error,
    NotificationType notificationType
  ) {
    handleGenericRequestError(project, url, error, notificationType, null);
  }

  public static void handleGenericRequestError(
    Project project,
    String url,
    Exception error,
    NotificationType notificationType,
    @Nullable Runnable runnable
  ) {
    LOG.warn(error);

    boolean isSSLError = error instanceof SSLException;
    LocalizeValue message = isSSLError
                            ? GraphQLLocalize.graphqlNotificationSslCertErrorTitle()
                            : GraphQLLocalize.graphqlNotificationErrorTitle();

    Notification notification = NotificationService.getInstance()
      .newOfType(NOTIFICATION_GROUP, notificationType)
      .title(message)
      .content(GraphQLLocalize.graphqlNotificationContentRequestToUrlFailed(url))
      .create();
    if (isSSLError) {
      NotificationAction trustAllHostsAction = GraphQLIntrospectionService.getInstance(project).createTrustAllHostsAction();
      if (trustAllHostsAction != null) {
        notification.addAction(trustAllHostsAction);
      }
    }
    if (runnable != null) {
      addRetryQueryAction(notification, runnable);
    }
    addShowQueryErrorDetailsAction(project, notification, error);
    notification.notify(project);
  }

  public static void handleIntrospectionError(
    Project project,
    GraphQLConfigEndpoint endpoint,
    Exception e,
    @Nullable String content,
    String responseJson
  ) {
    LOG.warn(e);

    LocalizeValue body = content != null ? LocalizeValue.of(content) : GraphQLLocalize.graphqlNotificationIntrospectionErrorBody();

    Notification notification = NotificationService.getInstance()
      .newOfType(NOTIFICATION_GROUP, NotificationType.ERROR)
      .title(GraphQLLocalize.graphqlNotificationIntrospectionErrorTitle())
      .content(body)
      .important()
      .create();

    addRetryQueryAction(notification, () -> GraphQLIntrospectionService.getInstance(project).performIntrospectionQuery(endpoint));
    notifyAboutPossiblyInvalidIntrospectionSchema(notification, e);
    addShowQueryErrorDetailsAction(project, notification, e);
    notification.notify(project);

    GraphQLUIProjectService.getInstance(project).showQueryResult(responseJson);
  }

  public static String formatExceptionMessage(Throwable throwable) {
    String message = throwable.getMessage();
    return StringUtil.notNullize(StringUtil.decapitalize(message != null ? message : ""));
  }
}
