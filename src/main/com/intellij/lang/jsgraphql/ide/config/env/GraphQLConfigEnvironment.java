package com.intellij.lang.jsgraphql.ide.config.env;

import com.intellij.lang.jsgraphql.ide.resolve.GraphQLResolveUtil;
import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ServiceAPI;
import consulo.annotation.component.ServiceImpl;
import consulo.application.Application;
import consulo.application.ReadAction;
import consulo.application.progress.ProgressManager;
import consulo.application.util.concurrent.AppExecutorUtil;
import consulo.codeEditor.EditorFactory;
import consulo.component.util.ModificationTracker;
import consulo.component.util.SimpleModificationTracker;
import consulo.disposer.Disposable;
import consulo.document.Document;
import consulo.document.FileDocumentManager;
import consulo.document.event.DocumentEvent;
import consulo.document.event.DocumentListener;
import consulo.language.file.light.LightVirtualFile;
import consulo.logging.Logger;
import consulo.process.local.EnvironmentUtil;
import consulo.project.Project;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.util.lang.StringUtil;
import consulo.util.lang.ref.SimpleReference;
import consulo.virtualFileSystem.VirtualFile;
import consulo.virtualFileSystem.VirtualFileManager;
import consulo.virtualFileSystem.event.AsyncFileListener;
import consulo.virtualFileSystem.event.VFileContentChangeEvent;
import consulo.virtualFileSystem.event.VFileCopyEvent;
import consulo.virtualFileSystem.event.VFileCreateEvent;
import consulo.virtualFileSystem.event.VFileDeleteEvent;
import consulo.virtualFileSystem.event.VFileEvent;
import consulo.virtualFileSystem.event.VFileMoveEvent;
import consulo.virtualFileSystem.event.VFilePropertyChangeEvent;
import consulo.virtualFileSystem.util.VirtualFileUtil;
import io.github.cdimascio.dotenv.Dotenv;
import io.github.cdimascio.dotenv.DotenvBuilder;
import io.github.cdimascio.dotenv.DotenvException;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

@ServiceAPI(ComponentScope.PROJECT)
@ServiceImpl
@Singleton
public final class GraphQLConfigEnvironment implements ModificationTracker, Disposable, AsyncFileListener, DocumentListener {
  private static final Logger LOG = Logger.getInstance(GraphQLConfigEnvironment.class);

  public static Function<@Nullable String, @Nullable String> getEnvVariable = key -> key != null ? System.getProperty(key) : null;

  public static GraphQLConfigEnvironment getInstance(Project project) {
    return project.getInstance(GraphQLConfigEnvironment.class);
  }

  private static final Set<String> FILENAMES = new LinkedHashSet<>(List.of(
    ".env.local",
    ".env.development.local",
    ".env.development",
    ".env.dev.local",
    ".env.dev",
    ".env"
  ));

  private static final int SAVE_DOCUMENTS_DELAY = 2000;

  private final Project project;

  private final ConcurrentMap<VirtualFile, ConcurrentMap<String, String>> variables = new ConcurrentHashMap<>();
  private final SimpleModificationTracker modificationTracker = new SimpleModificationTracker();

  private final Set<WatchedFile> documentsToSave = ConcurrentHashMap.newKeySet();
  private final AtomicReference<@Nullable Future<?>> documentsSaveRequest = new AtomicReference<>();

  @Inject
  public GraphQLConfigEnvironment(Project project) {
    this.project = project;

    VirtualFileManager.getInstance().addAsyncFileListener(this, this);
    EditorFactory.getInstance().getEventMulticaster().addDocumentListener(this, this);
  }

  public GraphQLEnvironmentSnapshot createSnapshot(Collection<String> variables, @Nullable VirtualFile fileOrDir) {
    Map<String, @Nullable String> snapshot = new LinkedHashMap<>();
    for (String variable : variables) {
      snapshot.put(variable, getVariable(variable, fileOrDir));
    }
    return new GraphQLEnvironmentSnapshot(snapshot);
  }

  public void setExplicitVariable(String name, @Nullable String value, VirtualFile configFileOrDir) {
    VirtualFile key = getParentDirectory(configFileOrDir);
    if (key == null) return;
    ConcurrentMap<String, String> variables = this.variables.computeIfAbsent(key, it -> new ConcurrentHashMap<>());

    if (StringUtil.isEmptyOrSpaces(value)) {
      variables.remove(name);
    }
    else {
      variables.put(name, value);
    }

    notifyEnvironmentChanged();
  }

  public void setExplicitVariables(Map<String, @Nullable String> newVariables, VirtualFile configFileOrDir) {
    VirtualFile key = getParentDirectory(configFileOrDir);
    if (key == null) return;
    ConcurrentMap<String, String> variables = this.variables.computeIfAbsent(key, it -> new ConcurrentHashMap<>());

    newVariables.forEach((name, value) -> {
      if (StringUtil.isEmptyOrSpaces(value)) {
        variables.remove(name);
      }
      else {
        variables.put(name, value);
      }
    });

    notifyEnvironmentChanged();
  }

  public @Nullable String getExplicitVariable(String name, VirtualFile configFileOrDir) {
    VirtualFile key = getParentDirectory(configFileOrDir);
    if (key == null) return null;
    ConcurrentMap<String, String> explicitVariables = variables.get(key);
    return explicitVariables != null ? explicitVariables.get(name) : null;
  }

  private @Nullable String getVariable(String name, @Nullable VirtualFile fileOrDir) {
    // Try to load the variable from the jvm parameters
    String value = getEnvVariable.apply(name);
    if (StringUtil.isEmptyOrSpaces(value) && fileOrDir != null) {
      value = getExplicitVariable(name, fileOrDir);
    }
    if (StringUtil.isEmptyOrSpaces(value)) {
      value = tryToGetVariableFromDotEnvFile(name, fileOrDir);
    }
    if (StringUtil.isEmptyOrSpaces(value)) {
      value = EnvironmentUtil.getValue(name);
    }
    return value;
  }

  private @Nullable String tryToGetVariableFromDotEnvFile(String varName, @Nullable VirtualFile fileOrDir) {
    VirtualFile closestEnvFile = findClosestEnvFile(fileOrDir);
    String value = closestEnvFile != null ? findVariableValueInFile(closestEnvFile, varName) : null;
    if (value == null) {
      VirtualFile projectDir = project.getBaseDir();
      VirtualFile envFile = projectDir != null ? findEnvFileInDirectory(projectDir) : null;
      value = envFile != null ? findVariableValueInFile(envFile, varName) : null;
    }
    return value;
  }

  private @Nullable VirtualFile findClosestEnvFile(@Nullable VirtualFile fileOrDir) {
    if (fileOrDir == null) return null;

    return ReadAction.compute(() -> {
      SimpleReference<VirtualFile> result = new SimpleReference<>();
      GraphQLResolveUtil.processDirectoriesUpToContentRoot(project, fileOrDir, it -> {
        result.set(findEnvFileInDirectory(it));
        return result.isNull();
      });
      return result.get();
    });
  }

  private @Nullable String findVariableValueInFile(VirtualFile file, String name) {
    try {
      if (Application.get().isUnitTestMode()) {
        return loadFromVirtualFile(file).get(name);
      }

      Dotenv dotenv = createDotenvBuilder(file.getParent().getPath()).filename(file.getName()).load();
      return dotenv.get(name);
    }
    catch (DotenvException e) {
      LOG.warn(e);
      return null;
    }
  }

  // test only, dotenv can't read from the TempFS
  private Map<String, @Nullable String> loadFromVirtualFile(@Nullable VirtualFile file) {
    if (file == null) return Collections.emptyMap();
    String text;
    try {
      text = VirtualFileUtil.loadText(file);
    }
    catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    Map<String, @Nullable String> result = new LinkedHashMap<>();
    text.lines()
      .map(it -> it.split("=", 2))
      .filter(it -> it.length > 0)
      .forEach(it -> result.put(it[0].trim(), it.length > 1 ? it[1].trim() : null));
    return result;
  }

  private @Nullable VirtualFile findEnvFileInDirectory(VirtualFile dir) {
    if (!dir.isDirectory()) return null;

    for (String candidate : FILENAMES) {
      VirtualFile file = dir.findChild(candidate);
      if (file != null && file.isValid()) {
        return file;
      }
    }
    return null;
  }

  public void notifyEnvironmentChanged() {
    if (project.isDisposed()) return;

    modificationTracker.incModificationCount();
    project.getMessageBus().syncPublisher(GraphQLConfigEnvironmentListener.class).onEnvironmentChanged();
  }

  private DotenvBuilder createDotenvBuilder(String path) {
    return Dotenv
      .configure()
      .directory(path)
      .ignoreIfMalformed()
      .ignoreIfMissing();
  }

  @Override
  public long getModificationCount() {
    return modificationTracker.getModificationCount();
  }

  private static @Nullable VirtualFile getParentDirectory(VirtualFile receiver) {
    return receiver.isDirectory() ? receiver : receiver.getParent();
  }

  @Override
  public @Nullable ChangeApplier prepareChange(List<? extends VFileEvent> events) {
    boolean changed = false;

    for (VFileEvent event : events) {
      if (changed) break;

      if (event instanceof VFileCreateEvent createEvent) {
        if (FILENAMES.contains(createEvent.getChildName())) {
          changed = true;
        }
      }
      else if (event instanceof VFileCopyEvent copyEvent) {
        if (FILENAMES.contains(copyEvent.getNewChildName())) {
          changed = true;
        }
      }
      else if (event instanceof VFileDeleteEvent deleteEvent) {
        if (FILENAMES.contains(deleteEvent.getFile().getName())) {
          changed = true;
        }
      }
      else if (event instanceof VFileContentChangeEvent contentChangeEvent) {
        if (FILENAMES.contains(contentChangeEvent.getFile().getName())) {
          changed = true;
        }
      }
      else if (event instanceof VFileMoveEvent moveEvent) {
        if (FILENAMES.contains(moveEvent.getFile().getName())) {
          changed = true;
        }
      }
      else if (event instanceof VFilePropertyChangeEvent propertyChangeEvent) {
        if (VirtualFile.PROP_NAME.equals(propertyChangeEvent.getPropertyName())) {
          if (FILENAMES.contains(propertyChangeEvent.getOldValue()) || FILENAMES.contains(propertyChangeEvent.getNewValue())) {
            changed = true;
          }
        }
      }
    }

    if (!changed) {
      return null;
    }

    return new ChangeApplier() {
      @Override
      public void afterVfsChange() {
        notifyEnvironmentChanged();
      }
    };
  }

  @Override
  public void documentChanged(DocumentEvent event) {
    VirtualFile file = FileDocumentManager.getInstance().getFile(event.getDocument());
    if (file == null) return;
    if (file instanceof LightVirtualFile || !FILENAMES.contains(file.getName())) return;

    documentsToSave.add(new WatchedFile(file, event.getDocument()));
    scheduleDocumentSave();
  }

  private void scheduleDocumentSave() {
    if (Application.get().isUnitTestMode()) {
      Application.get().invokeLater(this::saveDocuments);
    }
    else {
      Future<?> request = AppExecutorUtil.getAppScheduledExecutorService().schedule(() -> {
        if (!project.isDisposed()) {
          project.getUIAccess().give(this::saveDocuments);
        }
      }, SAVE_DOCUMENTS_DELAY, TimeUnit.MILLISECONDS);
      Future<?> previous = documentsSaveRequest.getAndSet(request);
      if (previous != null) {
        previous.cancel(false);
      }
    }
  }

  @RequiredUIAccess
  private void saveDocuments() {
    if (project.isDisposed() || documentsToSave.isEmpty()) {
      return;
    }

    FileDocumentManager documentManager = FileDocumentManager.getInstance();
    Set<WatchedFile> watchedFiles = new HashSet<>(documentsToSave);
    documentsToSave.removeAll(watchedFiles);
    watchedFiles.stream()
      .filter(it -> it.file.isValid())
      .forEach(it -> {
        ProgressManager.checkCanceled();
        documentManager.saveDocument(it.document);
      });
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
