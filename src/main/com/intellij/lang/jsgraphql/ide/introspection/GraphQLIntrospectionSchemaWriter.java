package com.intellij.lang.jsgraphql.ide.introspection;

import com.intellij.lang.jsgraphql.GraphQLConcurrencyUtil;
import com.intellij.lang.jsgraphql.GraphQLSettings;
import com.intellij.lang.jsgraphql.ide.introspection.GraphQLIntrospectionService.IntrospectionOutput;
import com.intellij.lang.jsgraphql.ide.notifications.GraphQLNotificationUtil;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import consulo.annotation.access.RequiredWriteAction;
import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ServiceAPI;
import consulo.annotation.component.ServiceImpl;
import consulo.application.ReadAction;
import consulo.application.WriteAction;
import consulo.application.util.registry.Registry;
import consulo.component.ProcessCanceledException;
import consulo.document.Document;
import consulo.document.FileDocumentManager;
import consulo.fileEditor.FileEditor;
import consulo.fileEditor.FileEditorManager;
import consulo.fileEditor.TextEditor;
import consulo.ide.action.CreateFileAction;
import consulo.language.codeStyle.CodeStyleManager;
import consulo.language.editor.WriteCommandAction;
import consulo.language.psi.PsiDirectory;
import consulo.language.psi.PsiDocumentManager;
import consulo.language.psi.PsiFile;
import consulo.language.psi.PsiManager;
import consulo.logging.Logger;
import consulo.project.Project;
import consulo.project.ui.notification.Notification;
import consulo.project.ui.notification.NotificationService;
import consulo.ui.UIAccess;
import consulo.ui.UIAction;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.undoRedo.CommandProcessor;
import consulo.util.concurrent.coroutine.Coroutine;
import consulo.util.concurrent.coroutine.CoroutineScope;
import consulo.util.dataholder.Key;
import consulo.util.io.FileUtil;
import consulo.util.lang.StringUtil;
import consulo.util.lang.function.ThrowableSupplier;
import consulo.util.lang.ref.SimpleReference;
import consulo.virtualFileSystem.VirtualFile;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

@ServiceAPI(ComponentScope.PROJECT)
@ServiceImpl
@Singleton
public final class GraphQLIntrospectionSchemaWriter {
  private static final Logger LOG = Logger.getInstance(GraphQLIntrospectionSchemaWriter.class);

  private static final Key<Boolean> SKIP_FORMATTING_KEY = Key.create("graphql.introspection.skip.formatting");

  private static final Object NO_INPUT = new Object();

  private final Project myProject;
  private final NotificationService myNotificationService;

  @Inject
  public GraphQLIntrospectionSchemaWriter(Project project, NotificationService notificationService) {
    myProject = project;
    myNotificationService = notificationService;
  }

  public static GraphQLIntrospectionSchemaWriter getInstance(Project project) {
    return project.getInstance(GraphQLIntrospectionSchemaWriter.class);
  }

  /**
   * This method could take a very long time to execute, since a schema might have a size of 260k lines (e.g., Atlassian's schema).
   */
  public CompletableFuture<?> createOrUpdateIntrospectionFile(IntrospectionOutput output, VirtualFile dir, String fileName) {
    String header = switch (output.format()) {
      case SDL -> "# This file was generated. Do not edit manually.\n\n";
      case JSON -> "";
    };

    FileDocumentManager fileDocumentManager = FileDocumentManager.getInstance();
    PsiDocumentManager psiDocumentManager = PsiDocumentManager.getInstance(myProject);

    CoroutineScope scope = CoroutineScope.of(myProject.coroutineContext());
    scope.putCopyableUserData(UIAccess.KEY, myProject.getUIAccess());

    return Coroutine
      .first(UIAction.<Object, VirtualFile>apply(ignored -> runUndoTransparentWriteAction(
        () -> createOrUpdateSchemaFile(myProject, dir, FileUtil.toSystemIndependentName(fileName))
      )))
      .then(UIAction.<VirtualFile, VirtualFile>apply(outputFile -> {
        Document document = getDocument(fileDocumentManager, outputFile);
        runUndoTransparentWriteAction(() -> {
          document.setText(StringUtil.convertLineSeparators(header + output.schemaText()));
          psiDocumentManager.commitDocument(document);
          return document;
        });
        return outputFile;
      }))
      .then(UIAction.<VirtualFile, VirtualFile>apply(outputFile -> {
        reformatDocumentIfNeeded(psiDocumentManager, outputFile, getDocument(fileDocumentManager, outputFile));
        return outputFile;
      }))
      .then(UIAction.<VirtualFile, VirtualFile>apply(outputFile -> {
        Document document = getDocument(fileDocumentManager, outputFile);
        WriteAction.run(() -> {
          psiDocumentManager.doPostponedOperationsAndUnblockDocument(document);
          psiDocumentManager.commitDocument(document);
          fileDocumentManager.saveDocument(document);
        });
        return outputFile;
      }))
      .then(UIAction.<VirtualFile, VirtualFile>apply(outputFile -> {
        openSchemaInEditor(myProject, outputFile);
        return outputFile;
      }))
      .runAsync(scope, NO_INPUT)
      .toFuture()
      .handle((outputFile, error) -> {
        if (error != null) {
          handleError(GraphQLIntrospectionUtil.unwrapError(error), dir, fileName);
        }
        return null;
      });
  }

  private void handleError(Throwable e, VirtualFile dir, String fileName) {
    if (e instanceof ProcessCanceledException || GraphQLConcurrencyUtil.isCancellation(e)) {
      return;
    }

    if (e instanceof IOException ioException) {
      LOG.info(e);
      Notification notification = myNotificationService
        .newError(GraphQLNotificationUtil.NOTIFICATION_GROUP)
        .title(GraphQLLocalize.graphqlNotificationErrorTitle())
        .content(GraphQLLocalize.graphqlNotificationUnableToCreateFile(fileName, dir.getPath()))
        .create();
      GraphQLNotificationUtil.addShowQueryErrorDetailsAction(myProject, notification, ioException);
      notification.notify(null);
    }
    else {
      LOG.error(e);
    }
  }

  private static Document getDocument(FileDocumentManager fileDocumentManager, VirtualFile outputFile) {
    Document document = fileDocumentManager.getDocument(outputFile);
    if (document == null) {
      throw new UncheckedIOException(new IOException("Unable to get document for created introspection file: " + outputFile));
    }
    return document;
  }

  @RequiredUIAccess
  private static <T> T runUndoTransparentWriteAction(@RequiredWriteAction ThrowableSupplier<T, IOException> action) {
    SimpleReference<T> result = SimpleReference.create();
    CommandProcessor.getInstance().runUndoTransparentAction(() -> {
      try {
        result.set(WriteAction.compute(action));
      }
      catch (IOException e) {
        throw new UncheckedIOException(e);
      }
    });
    return result.requiredGet();
  }

  @RequiredUIAccess
  private void reformatDocumentIfNeeded(PsiDocumentManager psiDocumentManager, VirtualFile outputFile, Document document) {
    if (shouldSkipFormatting(outputFile, document)) {
      LOG.info("Skipping reformat of generated SDL file: " + outputFile);
      return;
    }

    PsiFile psiFile = psiDocumentManager.getPsiFile(document);
    if (psiFile != null) {
      WriteCommandAction.writeCommandAction(myProject)
        .withName(GraphQLLocalize.graphqlCommandNameReformatGeneratedGraphqlSdl().get())
        .run(() -> {
          long start = System.nanoTime();
          CodeStyleManager.getInstance(myProject).reformat(psiFile);
          long durationMillis = (System.nanoTime() - start) / 1_000_000;
          if (durationMillis > Registry.intValue("graphql.schema.reformat.timeout", 3000)) {
            String duration = String.format(Locale.ROOT, "%.3fs", durationMillis / 1000.0);
            LOG.warn("Timed out (" + duration + ") waiting for reformat to complete: " + outputFile);
            outputFile.putUserData(SKIP_FORMATTING_KEY, true);
          }
        });
    }
  }

  private static boolean shouldSkipFormatting(VirtualFile outputFile, Document document) {
    return ReadAction.compute(() -> Boolean.TRUE.equals(outputFile.getUserData(SKIP_FORMATTING_KEY)) ||
                                    document.getLineCount() >= Registry.intValue("graphql.schema.reformat.line.count.threshold", 80000));
  }

  @RequiredUIAccess
  private void openSchemaInEditor(Project project, VirtualFile file) {
    if (!GraphQLSettings.getSettings(project).isOpenEditorWithIntrospectionResult()) {
      return;
    }

    FileEditorManager.getInstance(project).openFileAsync(file, true, true).whenCompleteAsync((result, error) -> {
      if (error != null || result == null || !(result.getFirstEditor() instanceof TextEditor)) {
        showUnableToOpenEditorNotification(file);
      }
    }, UIAccess.current());
  }

  @RequiredWriteAction
  private static VirtualFile createOrUpdateSchemaFile(Project project, VirtualFile dir, String fileName) throws IOException {
    VirtualFile outputFile = dir.findFileByRelativePath(fileName);
    if (outputFile == null) {
      PsiDirectory directory = PsiManager.getInstance(project).findDirectory(dir);
      if (directory == null) {
        throw new IOException("Unable to find directory for introspection file: " + dir.getPath());
      }
      CreateFileAction.MkDirs result = new CreateFileAction.MkDirs(fileName, directory);
      outputFile = result.directory.getVirtualFile().createChildData(dir, result.newName);
    }
    return outputFile;
  }

  private void showUnableToOpenEditorNotification(VirtualFile file) {
    myNotificationService
      .newError(GraphQLNotificationUtil.NOTIFICATION_GROUP)
      .title(GraphQLLocalize.graphqlNotificationErrorTitle())
      .content(GraphQLLocalize.graphqlNotificationUnableToOpenEditor(file.getPath()))
      .notify(null);
  }
}
