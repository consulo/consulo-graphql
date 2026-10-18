package com.intellij.lang.jsgraphql.ide.introspection;

import com.intellij.lang.jsgraphql.ide.introspection.GraphQLIntrospectionService.IntrospectionOutput;
import com.intellij.lang.jsgraphql.ide.notifications.GraphQLNotificationUtil;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import consulo.application.ReadAction;
import consulo.component.ProcessCanceledException;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFile;
import consulo.language.psi.SmartPsiElementPointer;
import consulo.logging.Logger;
import consulo.project.Project;
import consulo.project.ui.notification.Notification;
import consulo.project.ui.notification.NotificationService;
import consulo.virtualFileSystem.VirtualFile;

import java.util.concurrent.CancellationException;

public class GraphQLConvertJsonIntrospectionToSdlCommand implements Runnable {
  private static final Logger LOG = Logger.getInstance(GraphQLConvertJsonIntrospectionToSdlCommand.class);

  private final Project myProject;
  private final SmartPsiElementPointer<PsiElement> myElementPointer;

  public GraphQLConvertJsonIntrospectionToSdlCommand(Project project, SmartPsiElementPointer<PsiElement> elementPointer) {
    myProject = project;
    myElementPointer = elementPointer;
  }

  @Override
  public void run() {
    myProject.getApplication().executeOnPooledThread(() -> {
      if (myProject.isDisposed()) {
        return;
      }

      PsiElement element = ReadAction.compute(myElementPointer::getElement);
      if (element == null) {
        LOG.warn("Failed to find PSI element for introspection JSON file");
        return;
      }

      try {
        PsiFile containingFile = ReadAction.compute(element::getContainingFile);
        String introspectionJson = ReadAction.compute(containingFile::getText);
        VirtualFile jsonFile = containingFile.getVirtualFile();
        VirtualFile outputDir = jsonFile.getParent();
        String outputFileName = jsonFile.getNameWithoutExtension() + ".graphql";
        if (outputDir == null) {
          LOG.error("Failed to find output directory for introspection JSON file");
          return;
        }
        String schemaAsSDL = GraphQLIntrospectionService.printIntrospectionAsGraphQL(myProject, introspectionJson);

        GraphQLIntrospectionSchemaWriter.getInstance(myProject).createOrUpdateIntrospectionFile(
          new IntrospectionOutput(schemaAsSDL, GraphQLIntrospectionService.IntrospectionOutputFormat.SDL),
          outputDir,
          outputFileName
        );
      }
      catch (ProcessCanceledException | CancellationException e) {
        throw e;
      }
      catch (Exception e) {
        Notification notification = myProject.getApplication().getInstance(NotificationService.class)
          .newError(GraphQLNotificationUtil.NOTIFICATION_GROUP)
          .title(GraphQLLocalize.graphqlNotificationIntrospectionErrorTitle())
          .content(GraphQLLocalize.graphqlNotificationIntrospectionErrorBody())
          .important()
          .create();

        GraphQLNotificationUtil.notifyAboutPossiblyInvalidIntrospectionSchema(notification, e);
        GraphQLNotificationUtil.addShowQueryErrorDetailsAction(myProject, notification, e);
        notification.notify(null);
      }
    });
  }
}
