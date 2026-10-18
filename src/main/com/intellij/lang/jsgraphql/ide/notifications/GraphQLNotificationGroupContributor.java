package com.intellij.lang.jsgraphql.ide.notifications;

import consulo.annotation.component.ExtensionImpl;
import consulo.project.ui.notification.NotificationGroup;
import consulo.project.ui.notification.NotificationGroupContributor;

import java.util.function.Consumer;

@ExtensionImpl
public final class GraphQLNotificationGroupContributor implements NotificationGroupContributor {
  @Override
  public void contribute(Consumer<NotificationGroup> registrator) {
    registrator.accept(GraphQLNotificationUtil.NOTIFICATION_GROUP);
  }
}
