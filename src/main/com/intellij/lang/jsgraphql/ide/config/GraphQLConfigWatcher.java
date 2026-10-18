package com.intellij.lang.jsgraphql.ide.config;

import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ServiceAPI;
import consulo.annotation.component.ServiceImpl;
import consulo.application.Application;
import consulo.application.WriteAction;
import consulo.application.progress.ProgressManager;
import consulo.application.util.concurrent.AppExecutorUtil;
import consulo.codeEditor.EditorFactory;
import consulo.disposer.Disposable;
import consulo.document.Document;
import consulo.document.FileDocumentManager;
import consulo.document.event.DocumentEvent;
import consulo.document.event.DocumentListener;
import consulo.language.file.light.LightVirtualFile;
import consulo.project.Project;
import consulo.virtualFileSystem.VirtualFile;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.jspecify.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Watches for changes in the GraphQL config files and saves them on disk after a small delay
 * to trigger the VFS refresh and start reloading the config.
 */
@ServiceAPI(ComponentScope.PROJECT)
@ServiceImpl
@Singleton
public final class GraphQLConfigWatcher implements Disposable {
  public static GraphQLConfigWatcher getInstance(Project project) {
    return project.getInstance(GraphQLConfigWatcher.class);
  }

  private static final int SAVE_DOCUMENTS_TIMEOUT = 2000;

  private final Project project;

  private final AtomicReference<@Nullable Future<?>> documentsSaveRequest = new AtomicReference<>();
  private final Set<WatchedFile> documentsToSave = ConcurrentHashMap.newKeySet();

  @Inject
  public GraphQLConfigWatcher(Project project) {
    this.project = project;

    EditorFactory.getInstance().getEventMulticaster().addDocumentListener(new DocumentListener() {
      @Override
      public void documentChanged(DocumentEvent event) {
        VirtualFile virtualFile = FileDocumentManager.getInstance().getFile(event.getDocument());
        if (virtualFile != null &&
            !(virtualFile instanceof LightVirtualFile) &&
            GraphQLConfigConstants.CONFIG_NAMES.contains(virtualFile.getName())) {
          documentsToSave.add(new WatchedFile(virtualFile, event.getDocument()));
          scheduleDocumentSave();
        }
      }
    }, this);
  }

  private void scheduleDocumentSave() {
    if (project.isDisposed()) return;
    if (Application.get().isUnitTestMode()) return;

    Future<?> request = AppExecutorUtil.getAppScheduledExecutorService()
      .schedule(this::saveDocuments, SAVE_DOCUMENTS_TIMEOUT, TimeUnit.MILLISECONDS);
    Future<?> previous = documentsSaveRequest.getAndSet(request);
    if (previous != null) {
      previous.cancel(false);
    }
  }

  private void saveDocuments() {
    if (documentsToSave.isEmpty() || project.isDisposed()) {
      return;
    }

    project.getUIAccess().give(() -> WriteAction.run(() -> {
      FileDocumentManager documentManager = FileDocumentManager.getInstance();
      Set<WatchedFile> watchedFiles = new HashSet<>(documentsToSave);
      documentsToSave.removeAll(watchedFiles);
      List<Document> documents = watchedFiles.stream()
        .filter(it -> it.file.isValid())
        .map(it -> it.document)
        .toList();

      documents.forEach(it -> {
        ProgressManager.checkCanceled();
        documentManager.saveDocument(it);
      });
    }));
  }

  private static final class WatchedFile {
    private final VirtualFile file;
    private final Document document;

    private WatchedFile(VirtualFile file, Document document) {
      this.file = file;
      this.document = document;
    }

    @Override
    public boolean equals(Object o) {
      if (this == o) {
        return true;
      }
      if (!(o instanceof WatchedFile that)) {
        return false;
      }
      return file.equals(that.file) && document.equals(that.document);
    }

    @Override
    public int hashCode() {
      return Objects.hash(file, document);
    }

    @Override
    public String toString() {
      return "WatchedFile(file=" + file + ", document=" + document + ")";
    }
  }

  @Override
  public void dispose() {
    Future<?> request = documentsSaveRequest.getAndSet(null);
    if (request != null) {
      request.cancel(false);
    }
  }
}
