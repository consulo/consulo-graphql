package com.intellij.lang.jsgraphql.ide.introspection.source;

import com.intellij.json.JsonFileType;
import com.intellij.lang.jsgraphql.GraphQLConcurrencyUtil;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigListener;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigProvider;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLConfig;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLProjectConfig;
import com.intellij.lang.jsgraphql.ide.introspection.GraphQLIntrospectionUtil;
import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ServiceAPI;
import consulo.annotation.component.ServiceImpl;
import consulo.application.Application;
import consulo.application.ReadAction;
import consulo.application.concurrent.ApplicationConcurrency;
import consulo.component.ProcessCanceledException;
import consulo.disposer.Disposable;
import consulo.document.FileDocumentManager;
import consulo.language.psi.scope.GlobalSearchScope;
import consulo.language.psi.search.FileTypeIndex;
import consulo.logging.Logger;
import consulo.module.content.ProjectFileIndex;
import consulo.module.content.ProjectRootManager;
import consulo.project.Project;
import consulo.util.io.FileUtil;
import consulo.virtualFileSystem.VirtualFile;
import consulo.virtualFileSystem.VirtualFileManager;
import consulo.virtualFileSystem.event.AsyncFileListener;
import consulo.virtualFileSystem.event.VFileCreateEvent;
import consulo.virtualFileSystem.event.VFileDeleteEvent;
import consulo.virtualFileSystem.event.VFileEvent;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import static com.intellij.lang.jsgraphql.ide.introspection.source.GraphQLGeneratedSourcesManager.getGeneratedSdlDirPath;

@ServiceAPI(ComponentScope.PROJECT)
@ServiceImpl
@Singleton
public final class GraphQLGeneratedSourcesUpdater implements Disposable, AsyncFileListener, GraphQLConfigListener {
  private static final Logger LOG = Logger.getInstance(GraphQLGeneratedSourcesUpdater.class);

  private static final int REFRESH_DELAY = 500;

  private final Project myProject;

  private final ScheduledExecutorService myJsonSchemaSyncExecutor;
  private final Object myJsonSchemaSyncLock = new Object();
  private @Nullable ScheduledFuture<?> myJsonSchemaSyncRequest;

  private volatile Set<VirtualFile> myJsonSchemaFiles = Collections.emptySet();

  @Inject
  public GraphQLGeneratedSourcesUpdater(Project project, ApplicationConcurrency applicationConcurrency) {
    myProject = project;
    myJsonSchemaSyncExecutor = applicationConcurrency.createBoundedScheduledExecutorService("GraphQL JSON Schema Sync", 1);

    project.getMessageBus().connect(this).subscribe(GraphQLConfigListener.class, this);
    VirtualFileManager.getInstance().addAsyncFileListener(this, this);
  }

  public static GraphQLGeneratedSourcesUpdater getInstance(Project project) {
    return project.getInstance(GraphQLGeneratedSourcesUpdater.class);
  }

  @Override
  public @Nullable ChangeApplier prepareChange(List<? extends VFileEvent> events) {
    ProjectFileIndex fileIndex = ProjectRootManager.getInstance(myProject).getFileIndex();
    boolean changed = false;

    for (VFileEvent event : events) {
      if (event instanceof VFileCreateEvent createEvent) {
        if (FileUtil.extensionEquals(createEvent.getChildName(), JsonFileType.DEFAULT_EXTENSION)) {
          changed = true;
          break;
        }
        continue;
      }

      VirtualFile file = event.getFile();
      if (file == null) {
        continue;
      }
      if (!isInProject(fileIndex, file) && !FileUtil.isAncestor(getGeneratedSdlDirPath(), file.getPath(), false)) {
        continue;
      }

      if (event instanceof VFileDeleteEvent) {
        // regenerate GraphQL SDLs from cache directory on deletion
        VirtualFile parent = file.getParent();
        if (file.isDirectory() && FileUtil.pathsEqual(file.getPath(), getGeneratedSdlDirPath()) ||
            FileUtil.pathsEqual(parent != null ? parent.getPath() : null, getGeneratedSdlDirPath())
        ) {
          changed = true;
          break;
        }
      }
      if (myJsonSchemaFiles.contains(file)) {
        changed = true;
        break;
      }
      if (file.isDirectory() && !(event instanceof VFileDeleteEvent)) {
        if (hasJsonSchemaChildren(file)) {
          changed = true;
          break;
        }
      }
    }

    if (!changed) {
      return null;
    }

    return new ChangeApplier() {
      @Override
      public void afterVfsChange() {
        scheduleJsonSchemaGeneration();
      }
    };
  }

  private static boolean isInProject(ProjectFileIndex fileIndex, VirtualFile file) {
    return fileIndex.isInContent(file) || fileIndex.isInLibrary(file);
  }

  private boolean hasJsonSchemaChildren(VirtualFile file) {
    Set<VirtualFile> jsonSchemaFiles = myJsonSchemaFiles;
    for (VirtualFile child : file.getChildren()) {
      if (jsonSchemaFiles.contains(child) || child.getFileType() == JsonFileType.INSTANCE) {
        return true;
      }
    }
    return false;
  }

  @Override
  public void onConfigurationChanged() {
    scheduleJsonSchemaGeneration();
  }

  public void scheduleJsonSchemaGeneration() {
    if (myProject.isDisposed()) {
      return;
    }
    // generate manually when needed
    if (Application.get().isUnitTestMode()) {
      return;
    }

    synchronized (myJsonSchemaSyncLock) {
      ScheduledFuture<?> request = myJsonSchemaSyncRequest;
      if (request != null) {
        request.cancel(false);
      }
      myJsonSchemaSyncRequest =
        myJsonSchemaSyncExecutor.schedule(this::runScheduledJsonSchemaFilesGeneration, REFRESH_DELAY, TimeUnit.MILLISECONDS);
    }
  }

  private void runScheduledJsonSchemaFilesGeneration() {
    try {
      runJsonSchemaFilesGeneration();
    }
    catch (Exception e) {
      if (!(e instanceof ProcessCanceledException) && !GraphQLConcurrencyUtil.isCancellation(e)) {
        LOG.error(e);
      }
    }
  }

  public void runJsonSchemaFilesGeneration() {
    if (myProject.isDisposed()) {
      return;
    }
    updateCachedSchemas(findJsonSchemaCandidates());
  }

  private Set<VirtualFile> findJsonSchemaCandidates() {
    GlobalSearchScope schemaScope = ReadAction.compute(() -> {
      GlobalSearchScope result = null;
      for (GraphQLConfig config : GraphQLConfigProvider.getInstance(myProject).getAllConfigs()) {
        for (GraphQLProjectConfig projectConfig : config.getProjects().values()) {
          GlobalSearchScope scope = projectConfig.getSchemaScope();
          result = result == null ? scope : result.union(scope);
        }
      }
      return result;
    });
    if (schemaScope == null) {
      return Collections.emptySet();
    }

    FileDocumentManager fileDocumentManager = FileDocumentManager.getInstance();
    Collection<VirtualFile> files = ReadAction.nonBlocking(() -> FileTypeIndex.getFiles(JsonFileType.INSTANCE, schemaScope))
      .inSmartMode(myProject)
      .executeSynchronously();

    Set<VirtualFile> result = new LinkedHashSet<>();
    for (VirtualFile file : files) {
      if (ReadAction.compute(() -> GraphQLIntrospectionUtil.isJsonSchemaCandidate(fileDocumentManager.getDocument(file)))) {
        result.add(file);
      }
    }
    return result;
  }

  private void updateCachedSchemas(Set<VirtualFile> newSchemas) {
    GraphQLGeneratedSourcesManager generatedSourcesManager = GraphQLGeneratedSourcesManager.getInstance(myProject);
    Set<VirtualFile> prevSchemas = myJsonSchemaFiles;
    myJsonSchemaFiles = Collections.unmodifiableSet(newSchemas);

    for (VirtualFile virtualFile : newSchemas) {
      generatedSourcesManager.requestGeneratedFile(virtualFile);
    }

    if (!prevSchemas.equals(newSchemas)) {
      generatedSourcesManager.sourcesChanged();
    }
  }

  @Override
  public void dispose() {
    synchronized (myJsonSchemaSyncLock) {
      ScheduledFuture<?> request = myJsonSchemaSyncRequest;
      if (request != null) {
        request.cancel(false);
      }
      myJsonSchemaSyncRequest = null;
    }
  }
}
