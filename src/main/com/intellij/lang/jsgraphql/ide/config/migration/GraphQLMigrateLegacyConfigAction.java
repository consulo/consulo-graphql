package com.intellij.lang.jsgraphql.ide.config.migration;

import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigConstants;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigEvaluationStatus;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigFactory;
import com.intellij.lang.jsgraphql.ide.config.loader.GraphQLConfigLoader;
import com.intellij.lang.jsgraphql.ide.config.serialization.GraphQLConfigPrinter;
import com.intellij.lang.jsgraphql.ide.notifications.GraphQLNotificationUtil;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import consulo.annotation.component.ActionImpl;
import consulo.document.Document;
import consulo.document.FileDocumentManager;
import consulo.fileEditor.FileEditorManager;
import consulo.language.codeStyle.CodeStyleManager;
import consulo.language.editor.WriteCommandAction;
import consulo.language.psi.PsiDocumentManager;
import consulo.language.psi.PsiFile;
import consulo.project.Project;
import consulo.project.ui.notification.Notification;
import consulo.project.ui.notification.NotificationService;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.ui.ex.action.AnAction;
import consulo.ui.ex.action.AnActionEvent;
import consulo.ui.ex.action.AnActionWithSyncUpdate;
import consulo.virtualFileSystem.VirtualFile;
import consulo.virtualFileSystem.util.VirtualFileUtil;

import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@ActionImpl(id = GraphQLMigrateLegacyConfigAction.ACTION_ID)
public final class GraphQLMigrateLegacyConfigAction extends AnAction implements AnActionWithSyncUpdate {
  public static final String ACTION_ID = "GraphQLMigrateLegacyConfig";

  private static final Pattern LEGACY_ENV_VARIABLE = Pattern.compile("\\$\\{env:([ \\w]+)}");

  public GraphQLMigrateLegacyConfigAction() {
    super(GraphQLLocalize.actionGraphqlMigrateLegacyConfigText());
  }

  @Override
  public void update(AnActionEvent e) {
    VirtualFile file = e.getData(VirtualFile.KEY);
    e.getPresentation().setVisible(file != null && GraphQLConfigConstants.GRAPHQLCONFIG.equals(file.getName()));
  }

  @Override
  @RequiredUIAccess
  public void actionPerformed(AnActionEvent e) {
    Project project = e.getData(Project.KEY);
    if (project == null) return;
    VirtualFile sourceFile = e.getData(VirtualFile.KEY);
    if (sourceFile == null) return;
    if (!GraphQLConfigConstants.GRAPHQLCONFIG.equals(sourceFile.getName())) return;
    VirtualFile parent = sourceFile.getParent();
    if (parent == null || !parent.isValid() || !parent.isDirectory()) return;
    VirtualFile dir = parent;

    GraphQLConfigLoader.Result result = GraphQLConfigLoader.getInstance(project).load(sourceFile);
    if (result.getStatus() == GraphQLConfigEvaluationStatus.ERROR) {
      NotificationService.getInstance()
        .newError(GraphQLNotificationUtil.NOTIFICATION_GROUP)
        .title(GraphQLLocalize.graphqlNotificationConfigurationError())
        .content(GraphQLLocalize.graphqlNotificationInvalidConfigFile())
        .notify(null);
      return;
    }

    String source = result.getData() != null ? GraphQLConfigPrinter.toYml(result.getData()) : null;
    Matcher matcher = LEGACY_ENV_VARIABLE.matcher(source != null ? source : "");
    StringBuilder builder = new StringBuilder();
    while (matcher.find()) {
      matcher.appendReplacement(builder, Matcher.quoteReplacement("${" + matcher.group(1).trim() + "}"));
    }
    matcher.appendTail(builder);
    String text = builder.toString();

    WriteCommandAction.runWriteCommandAction(project, GraphQLLocalize.actionGraphqlMigrateLegacyConfigText().get(), null, () -> {
      VirtualFile newFile;
      try {
        VirtualFile created = dir.createChildData(this, GraphQLConfigFactory.PREFERRED_CONFIG);
        VirtualFileUtil.saveText(created, text);
        created.refresh(false, false);
        newFile = created;
      }
      catch (IOException ex) {
        Notification notification = NotificationService.getInstance()
          .newError(GraphQLNotificationUtil.NOTIFICATION_GROUP)
          .title(GraphQLLocalize.graphqlNotificationErrorTitle())
          .content(GraphQLLocalize.graphqlNotificationUnableToCreateFile(
            GraphQLConfigFactory.PREFERRED_CONFIG,
            dir.getPath()
          ))
          .create();
        GraphQLNotificationUtil.addShowQueryErrorDetailsAction(project, notification, ex);
        notification.notify(null);
        return;
      }

      try {
        sourceFile.delete(this);
      }
      catch (IOException ex) {
        Notification notification = NotificationService.getInstance()
          .newError(GraphQLNotificationUtil.NOTIFICATION_GROUP)
          .title(GraphQLLocalize.graphqlNotificationErrorTitle())
          .content(GraphQLLocalize.graphqlNotificationUnableToDeleteFile(
            sourceFile.getName(),
            dir.getPath()
          ))
          .create();
        GraphQLNotificationUtil.addShowQueryErrorDetailsAction(project, notification, ex);
        notification.notify(null);
      }

      FileDocumentManager fileDocumentManager = FileDocumentManager.getInstance();
      PsiDocumentManager psiDocumentManager = PsiDocumentManager.getInstance(project);
      Document document = fileDocumentManager.getDocument(newFile);
      if (document == null) return;
      PsiFile psiFile = psiDocumentManager.getPsiFile(document);
      if (psiFile == null) return;
      psiDocumentManager.commitDocument(document);
      CodeStyleManager.getInstance(project).reformat(psiFile);

      FileEditorManager.getInstance(project).openFileAsync(newFile, true);
    });
  }
}
