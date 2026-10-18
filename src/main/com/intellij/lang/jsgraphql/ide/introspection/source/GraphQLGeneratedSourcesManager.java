package com.intellij.lang.jsgraphql.ide.introspection.source;

import com.google.common.hash.Hashing;
import com.intellij.json.JsonFileType;
import com.intellij.lang.jsgraphql.GraphQLConcurrencyUtil;
import com.intellij.lang.jsgraphql.GraphQLFileType;
import com.intellij.lang.jsgraphql.GraphQLUtil;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigConstants;
import com.intellij.lang.jsgraphql.ide.introspection.GraphQLIntrospectionService;
import com.intellij.lang.jsgraphql.ide.introspection.GraphQLIntrospectionUtil;
import com.intellij.lang.jsgraphql.ide.resolve.GraphQLScopeDependency;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import com.intellij.lang.jsgraphql.schema.GraphQLSchemaContentTracker;
import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ServiceAPI;
import consulo.annotation.component.ServiceImpl;
import consulo.application.Application;
import consulo.application.ReadAction;
import consulo.application.WriteAction;
import consulo.application.concurrent.ApplicationConcurrency;
import consulo.application.progress.ProgressManager;
import consulo.component.ProcessCanceledException;
import consulo.component.persist.PersistentStateComponent;
import consulo.component.persist.RoamingType;
import consulo.component.persist.State;
import consulo.component.persist.Storage;
import consulo.component.persist.StoragePathMacros;
import consulo.component.util.ModificationTracker;
import consulo.component.util.SimpleModificationTracker;
import consulo.container.boot.ContainerPathManager;
import consulo.disposer.Disposable;
import consulo.document.Document;
import consulo.document.FileDocumentManager;
import consulo.fileEditor.EditorNotifications;
import consulo.language.codeStyle.CodeStyleManager;
import consulo.language.editor.DaemonCodeAnalyzer;
import consulo.language.editor.WriteCommandAction;
import consulo.language.file.light.LightVirtualFile;
import consulo.language.psi.PsiDocumentManager;
import consulo.language.psi.PsiFile;
import consulo.language.psi.PsiManager;
import consulo.language.psi.scope.GlobalSearchScope;
import consulo.language.psi.scope.GlobalSearchScopesCore;
import consulo.logging.Logger;
import consulo.project.Project;
import consulo.ui.UIAccess;
import consulo.ui.UIAction;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.util.concurrent.coroutine.Coroutine;
import consulo.util.concurrent.coroutine.CoroutineScope;
import consulo.util.concurrent.coroutine.step.CodeExecution;
import consulo.util.concurrent.coroutine.step.CompletableFutureStep;
import consulo.util.io.FileUtil;
import consulo.util.xml.serializer.annotation.AbstractCollection;
import consulo.util.xml.serializer.annotation.Attribute;
import consulo.util.xml.serializer.annotation.Tag;
import consulo.virtualFileSystem.StandardFileSystems;
import consulo.virtualFileSystem.VirtualFile;
import consulo.virtualFileSystem.util.VirtualFileUtil;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.jspecify.annotations.Nullable;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

@ServiceAPI(ComponentScope.PROJECT)
@ServiceImpl
@Singleton
@State(
  name = "GraphQLGeneratedSources",
  storages = @Storage(value = StoragePathMacros.WORKSPACE_FILE, roamingType = RoamingType.DISABLED)
)
public final class GraphQLGeneratedSourcesManager
  implements Disposable, ModificationTracker, PersistentStateComponent<GraphQLGeneratedSourcesManager.GraphQLGeneratedSourceState> {
  private static final Logger LOG = Logger.getInstance(GraphQLGeneratedSourcesManager.class);

  private static final int NOTIFY_DELAY = 500;

  private static final int RETRY_DELAY = 5000;
  private static final int RETRIES_COUNT = 5;

  private static final Set<String> IGNORED_INTROSPECTION_FILES = createIgnoredIntrospectionFiles();

  private static final String GRAPHQL_SDL_DIR = "sdl";

  private static final Object NO_INPUT = new Object();

  public static GraphQLGeneratedSourcesManager getInstance(Project project) {
    return project.getInstance(GraphQLGeneratedSourcesManager.class);
  }

  public static String getGeneratedSdlDirPath() {
    return FileUtil.join(ContainerPathManager.get().getConfigPath(), GraphQLUtil.GRAPHQL_CACHE_DIR_NAME, GRAPHQL_SDL_DIR);
  }

  private static boolean isInGeneratedSourcesRoot(@Nullable VirtualFile file) {
    if (file == null || file.getFileType() != GraphQLFileType.INSTANCE) {
      return false;
    }
    VirtualFile parent = file.getParent();
    return parent != null &&
           parent.getName().equals(GRAPHQL_SDL_DIR) &&
           FileUtil.isAncestor(getGeneratedSdlDirPath(), file.getPath(), true);
  }

  private static Set<String> createIgnoredIntrospectionFiles() {
    Set<String> files = new LinkedHashSet<>(GraphQLConfigConstants.CONFIG_NAMES);
    files.add("package.json");
    return Collections.unmodifiableSet(files);
  }

  private final Project myProject;
  private final ApplicationConcurrency myApplicationConcurrency;

  private final ExecutorService mySdlGenerationExecutor;

  private final GeneratedEntriesMapping myMapping = new GeneratedEntriesMapping();
  private final Map<Source, CompletableFuture<?>> myPendingTasks = new ConcurrentHashMap<>();
  private final Map<Source, AtomicInteger> myRetries = new ConcurrentHashMap<>();

  private final SimpleModificationTracker myModificationTracker = new SimpleModificationTracker();

  private final Object myNotificationLock = new Object();
  private @Nullable ScheduledFuture<?> myNotificationRequest;

  @Inject
  public GraphQLGeneratedSourcesManager(Project project, ApplicationConcurrency applicationConcurrency) {
    myProject = project;
    myApplicationConcurrency = applicationConcurrency;
    mySdlGenerationExecutor = applicationConcurrency.createBoundedApplicationPoolExecutor("GraphQL SDL Generation", 1, this);
  }

  public GlobalSearchScope createGeneratedSourcesScope() {
    VirtualFile dir = StandardFileSystems.local().findFileByPath(getGeneratedSdlDirPath());
    if (dir == null) {
      return GlobalSearchScope.EMPTY_SCOPE;
    }
    return GlobalSearchScopesCore.directoryScope(myProject, dir, false);
  }

  public @Nullable VirtualFile requestGeneratedFile(@Nullable VirtualFile file) {
    if (file == null || myProject.isDisposed()) {
      return null;
    }

    Source source = Source.create(file);
    if (source == null) {
      return null;
    }
    GeneratedEntry entry = myMapping.get(source);
    if (entry != null) {
      VirtualFile entryOutput = entry.getOutput();
      if (entryOutput != null && !ReadAction.compute(entryOutput::isValid)) {
        removeEntry(source, entry);
        startAsyncProcessing(source);
        return null;
      }
    }

    if (entry == null || source.isEntryOutdated(entry)) {
      startAsyncProcessing(source);
    }

    VirtualFile output = entry != null && entry.getStatus() == RequestStatus.SUCCESS ? entry.getOutput() : null;
    return output != null && ReadAction.compute(output::isValid) ? output : null;
  }

  private void addEntry(Source source, @Nullable GeneratedEntry entry) {
    if (entry == null) {
      return;
    }

    myMapping.set(source, entry);
    sourcesChanged();
  }

  private void removeEntry(Source source, @Nullable GeneratedEntry entry) {
    if (entry == null) {
      return;
    }

    myMapping.remove(source, entry);
    sourcesChanged();
  }

  private void startAsyncProcessing(Source source) {
    myPendingTasks.compute(source, (key, operation) -> {
      // let the ongoing operation finish first
      if (operation != null && !operation.isDone()) {
        return operation;
      }

      CompletableFuture<?> task = scheduleTask(source);
      task.whenCompleteAsync((result, error) -> myPendingTasks.remove(source, task), myApplicationConcurrency.executor());
      return task;
    });
  }

  private void resetRetries(Source source) {
    myRetries.computeIfAbsent(source, key -> new AtomicInteger()).set(0);
  }

  private void scheduleRetry(Source source) {
    if (myProject.isDisposed() || Application.get().isUnitTestMode()) {
      return;
    }

    boolean retry = myRetries.computeIfAbsent(source, key -> new AtomicInteger()).incrementAndGet() <= RETRIES_COUNT;
    if (retry) {
      LOG.info("Retry GraphQL SDL generation: source=" + source);

      myApplicationConcurrency.getScheduledExecutorService()
        .schedule(() -> requestGeneratedFile(source.getFile()), RETRY_DELAY, TimeUnit.MILLISECONDS);
    }
    else {
      LOG.warn("Retry GraphQL SDL generation limit exceeded: source=" + source);
    }
  }

  private CompletableFuture<?> scheduleTask(Source source) {
    LOG.info("Scheduling SDL generation task: source=" + source);

    return generateEntryFromSource(source).handle((entry, error) -> {
      if (error == null) {
        processResult(source, entry);
        resetRetries(source);
      }
      else {
        Throwable cause = GraphQLIntrospectionUtil.unwrapError(error);
        if (!(cause instanceof ProcessCanceledException) && !GraphQLConcurrencyUtil.isCancellation(cause)) {
          if (Application.get().isUnitTestMode()) {
            LOG.error("GraphQL SDL generation failed: source=" + source, cause);
          }
          processResult(source, source.createErrorResult(cause));
        }
        else {
          LOG.warn("GraphQL SDL generation cancelled: source=" + source);
          scheduleRetry(source);
        }
      }
      return null;
    });
  }

  private CompletableFuture<GeneratedEntry> generateEntryFromSource(Source source) {
    return Coroutine
      .first(CompletableFutureStep.<Object, String>await(
        ignored -> CompletableFuture.supplyAsync(() -> printIntrospection(source), mySdlGenerationExecutor)
      ))
      .then(UIAction.<String, VirtualFile>apply(introspection -> writeGeneratedFile(source, introspection)))
      .then(CompletableFutureStep.<VirtualFile, VirtualFile>await(file -> reformat(file)
        .orTimeout(10, TimeUnit.SECONDS)
        .handle((ignored, error) -> {
          if (error != null) {
            Throwable cause = GraphQLIntrospectionUtil.unwrapError(error);
            if (!(cause instanceof TimeoutException)) {
              throw new CompletionException(cause);
            }
            LOG.warn("GraphQL SDL generation reformatting timed out: " + file);
          }
          return file;
        })
      ))
      .then(CodeExecution.<VirtualFile, GeneratedEntry>apply(source::createResult))
      .runAsync(newScope(), NO_INPUT)
      .toFuture();
  }

  private String printIntrospection(Source source) {
    String sourceText = ReadAction.compute(() -> {
      Document document = FileDocumentManager.getInstance().getDocument(source.getFile());
      return document != null ? document.getText() : null;
    });
    if (sourceText == null) {
      throw new UncheckedIOException(new FileNotFoundException("Unable to read file: " + source.getFile().getPath()));
    }

    String introspection = GraphQLIntrospectionService.printIntrospectionAsGraphQL(myProject, sourceText);

    ProgressManager.checkCanceled();
    return introspection;
  }

  @RequiredUIAccess
  private VirtualFile writeGeneratedFile(Source source, String introspection) {
    try {
      VirtualFile file = WriteAction.compute(() -> {
        VirtualFile dir = VirtualFileUtil.createDirectoryIfMissing(getGeneratedSdlDirPath());
        return dir != null ? dir.findOrCreateChildData(null, source.getTargetFileName()) : null;
      });
      if (file == null) {
        throw new IOException("Unable to create file in " + getGeneratedSdlDirPath() + ": " + source.getTargetFileName());
      }

      WriteAction.run(() -> {
        FileDocumentManager fileDocumentManager = FileDocumentManager.getInstance();
        if (fileDocumentManager.isFileModified(file)) {
          fileDocumentManager.reloadFiles(file);
        }

        VirtualFileUtil.saveText(file, introspection);
        file.refresh(false, false);
      });
      return file;
    }
    catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private CompletableFuture<?> reformat(VirtualFile file) {
    PsiDocumentManager psiDocumentManager = PsiDocumentManager.getInstance(myProject);
    FileDocumentManager fileDocumentManager = FileDocumentManager.getInstance();

    return Coroutine
      .first(UIAction.<Object, @Nullable Document>apply(ignored -> {
        Document document = fileDocumentManager.getDocument(file);
        if (document != null && !psiDocumentManager.isCommitted(document)) {
          WriteAction.run(() -> psiDocumentManager.commitDocument(document));
        }
        return document;
      }))
      .then(UIAction.<@Nullable Document, Object>apply(document -> {
        PsiFile psiFile = document != null ? psiDocumentManager.getPsiFile(document) : null;
        if (psiFile != null) {
          WriteCommandAction.writeCommandAction(myProject)
            .withName(GraphQLLocalize.graphqlCommandNameReformatGeneratedGraphqlSdl().get())
            .run(() -> CodeStyleManager.getInstance(myProject).reformat(psiFile));
        }
        return NO_INPUT;
      }))
      .runAsync(newScope(), NO_INPUT)
      .toFuture();
  }

  private CoroutineScope newScope() {
    CoroutineScope scope = CoroutineScope.of(myProject.coroutineContext());
    scope.putCopyableUserData(UIAccess.KEY, myProject.getUIAccess());
    return scope;
  }

  private void processResult(Source source, @Nullable GeneratedEntry result) {
    if (result == null) {
      LOG.warn("GraphQL SDL generation result is null: " + source);
      return;
    }

    if (result.getException() != null) {
      LOG.info("Error during GraphQL SDL generation: " + source, result.getException());
    }
    else {
      LOG.info("GraphQL SDL generation finished: " + source);
    }

    addEntry(source, result);
  }

  public void sourcesChanged() {
    if (myProject.isDisposed()) {
      return;
    }
    if (Application.get().isUnitTestMode()) {
      updateModificationTrackers();
      return;
    }

    synchronized (myNotificationLock) {
      ScheduledFuture<?> request = myNotificationRequest;
      if (request != null) {
        request.cancel(false);
      }
      myNotificationRequest = myApplicationConcurrency.getScheduledExecutorService()
        .schedule(this::notifySourcesChanged, NOTIFY_DELAY, TimeUnit.MILLISECONDS);
    }
  }

  private void notifySourcesChanged() {
    if (myProject.isDisposed()) {
      return;
    }

    updateModificationTrackers();
    myProject.getUIAccess().give(() -> {
      if (myProject.isDisposed()) {
        return;
      }
      PsiManager.getInstance(myProject).dropPsiCaches();
      EditorNotifications.getInstance(myProject).updateAllNotifications();
      DaemonCodeAnalyzer.getInstance(myProject).restart();
    });
  }

  private void updateModificationTrackers() {
    myModificationTracker.incModificationCount();
    GraphQLScopeDependency.getInstance(myProject).update();
    GraphQLSchemaContentTracker.getInstance(myProject).update();
  }

  public void reset() {
    myMapping.clear();
    myRetries.clear();
    sourcesChanged();
  }

  public boolean isSourceForGeneratedFile(@Nullable VirtualFile file) {
    Source source = Source.create(file);
    if (source == null) {
      return false;
    }
    return myMapping.get(source) != null;
  }

  public boolean isGeneratedFile(@Nullable VirtualFile file) {
    if (file == null) {
      return false;
    }

    if (myMapping.get(file) != null) {
      return true;
    }

    // need this for cases when the file mapping is not registered, but the file already exists is in the generated directory
    return isInGeneratedSourcesRoot(file);
  }

  public @Nullable VirtualFile getSourceFile(@Nullable VirtualFile generatedFile) {
    if (generatedFile == null) {
      return null;
    }
    Source source = myMapping.get(generatedFile);
    return source != null && source.getFile().isValid() ? source.getFile() : null;
  }

  public @Nullable Throwable getErrorForSource(@Nullable VirtualFile sourceFile) {
    Source source = Source.create(sourceFile);
    if (source == null) {
      return null;
    }
    GeneratedEntry entry = myMapping.get(source);
    return entry != null && entry.getStatus() == RequestStatus.ERROR ? entry.getException() : null;
  }

  public CompletableFuture<?> awaitPendingTasks() {
    return CompletableFuture.allOf(myPendingTasks.values().toArray(CompletableFuture[]::new));
  }

  @Override
  public long getModificationCount() {
    return myModificationTracker.getModificationCount();
  }

  @Override
  public void dispose() {
    synchronized (myNotificationLock) {
      ScheduledFuture<?> request = myNotificationRequest;
      if (request != null) {
        request.cancel(false);
      }
      myNotificationRequest = null;
    }
  }

  private static final class Source {
    private final VirtualFile myFile;
    private final long myTimeStamp;

    private Source(VirtualFile file) {
      myFile = file;
      myTimeStamp = file.getTimeStamp();
    }

    public VirtualFile getFile() {
      return myFile;
    }

    public String getTargetFileName() {
      String fileName = Hashing.sha256()
        .hashString(FileUtil.toSystemIndependentName(myFile.getPath()), StandardCharsets.UTF_8)
        .toString();
      return fileName + ".graphql";
    }

    public long getTimeStamp() {
      return myTimeStamp;
    }

    public boolean isEntryOutdated(GeneratedEntry entry) {
      return myTimeStamp != entry.getTimeStamp();
    }

    public GeneratedEntry createResult(VirtualFile file) {
      return new GeneratedEntry(RequestStatus.SUCCESS, myTimeStamp, file, null);
    }

    public GeneratedEntry createErrorResult(@Nullable Throwable e) {
      Throwable exception = e instanceof CompletionException && e.getCause() != null ? e.getCause() : e;
      return new GeneratedEntry(RequestStatus.ERROR, myTimeStamp, null, exception);
    }

    @Override
    public boolean equals(@Nullable Object other) {
      if (this == other) {
        return true;
      }
      if (other == null || getClass() != other.getClass()) {
        return false;
      }

      return myFile.equals(((Source)other).myFile);
    }

    @Override
    public int hashCode() {
      return myFile.hashCode();
    }

    @Override
    public String toString() {
      return "Source(file=" + myFile + ")";
    }

    public static @Nullable Source create(@Nullable VirtualFile file) {
      if (file == null ||
          !file.isValid() ||
          file instanceof LightVirtualFile ||
          IGNORED_INTROSPECTION_FILES.contains(file.getName()) ||
          file.getFileType() != JsonFileType.INSTANCE
      ) {
        return null;
      }

      return new Source(file);
    }
  }

  private static final class GeneratedEntry {
    private final RequestStatus myStatus;
    private final long myTimeStamp;
    private final @Nullable VirtualFile myOutput;
    private final @Nullable Throwable myException;

    private GeneratedEntry(RequestStatus status, long timeStamp, @Nullable VirtualFile output, @Nullable Throwable exception) {
      myStatus = status;
      myTimeStamp = timeStamp;
      myOutput = output;
      myException = exception;
    }

    public RequestStatus getStatus() {
      return myStatus;
    }

    public long getTimeStamp() {
      return myTimeStamp;
    }

    public @Nullable VirtualFile getOutput() {
      return myOutput;
    }

    public @Nullable Throwable getException() {
      return myException;
    }

    @Override
    public boolean equals(@Nullable Object o) {
      if (this == o) {
        return true;
      }
      if (!(o instanceof GeneratedEntry that)) {
        return false;
      }
      return myTimeStamp == that.myTimeStamp &&
             myStatus == that.myStatus &&
             Objects.equals(myOutput, that.myOutput) &&
             Objects.equals(myException, that.myException);
    }

    @Override
    public int hashCode() {
      return Objects.hash(myStatus, myTimeStamp, myOutput, myException);
    }

    @Override
    public String toString() {
      return "GeneratedEntry(status=" + myStatus +
             ", timeStamp=" + myTimeStamp +
             ", output=" + myOutput +
             ", exception=" + myException + ")";
    }
  }

  public enum RequestStatus {
    SUCCESS,
    ERROR,
  }

  @Override
  public GraphQLGeneratedSourceState getState() {
    List<GraphQLGeneratedSourceStateItem> items = new ArrayList<>();
    for (Map.Entry<Source, GeneratedEntry> mappingEntry : myMapping.getAll().entrySet()) {
      VirtualFile sourceFile = mappingEntry.getKey().getFile();
      if (!sourceFile.isValid()) {
        continue;
      }
      GeneratedEntry entry = mappingEntry.getValue();
      VirtualFile output = entry.getOutput();
      if (output == null || !output.isValid()) {
        continue;
      }
      items.add(new GraphQLGeneratedSourceStateItem(entry.getStatus(), entry.getTimeStamp(), sourceFile.getPath(), output.getPath()));
    }

    return new GraphQLGeneratedSourceState(items);
  }

  @Override
  public void loadState(GraphQLGeneratedSourceState state) {
    Map<Source, GeneratedEntry> items = new LinkedHashMap<>();
    if (state.items != null) {
      for (GraphQLGeneratedSourceStateItem item : state.items) {
        RequestStatus status = item.status;
        String sourcePath = item.sourcePath;
        String outputPath = item.outputPath;

        if (status == null ||
            sourcePath == null || sourcePath.isEmpty() ||
            outputPath == null || outputPath.isEmpty()
        ) {
          continue;
        }

        VirtualFile sourceFile = StandardFileSystems.local().findFileByPath(sourcePath);
        VirtualFile outputFile = StandardFileSystems.local().findFileByPath(outputPath);
        if (sourceFile == null || outputFile == null) {
          continue;
        }

        Source source = Source.create(sourceFile);
        if (source == null) {
          continue;
        }
        items.put(source, new GeneratedEntry(status, item.timeStamp, outputFile, null));
      }
    }

    if (!items.isEmpty()) {
      myMapping.replaceAll(items);

      myApplicationConcurrency.executor().execute(() -> {
        for (Source source : items.keySet()) {
          requestGeneratedFile(source.getFile());
        }
      });
    }
  }

  public static class GraphQLGeneratedSourceState {
    @Tag("sources")
    @AbstractCollection(surroundWithTag = false)
    public @Nullable List<GraphQLGeneratedSourceStateItem> items = new ArrayList<>();

    public GraphQLGeneratedSourceState() {
    }

    public GraphQLGeneratedSourceState(@Nullable List<GraphQLGeneratedSourceStateItem> items) {
      this.items = items;
    }

    @Override
    public boolean equals(@Nullable Object o) {
      if (this == o) {
        return true;
      }
      if (!(o instanceof GraphQLGeneratedSourceState that)) {
        return false;
      }
      return Objects.equals(items, that.items);
    }

    @Override
    public int hashCode() {
      return Objects.hashCode(items);
    }

    @Override
    public String toString() {
      return "GraphQLGeneratedSourceState(items=" + items + ")";
    }
  }

  @Tag("source")
  public static class GraphQLGeneratedSourceStateItem {
    @Attribute
    public @Nullable RequestStatus status;
    @Attribute
    public long timeStamp;
    @Tag
    public @Nullable String sourcePath;
    @Tag
    public @Nullable String outputPath;

    public GraphQLGeneratedSourceStateItem() {
    }

    public GraphQLGeneratedSourceStateItem(@Nullable RequestStatus status,
                                           long timeStamp,
                                           @Nullable String sourcePath,
                                           @Nullable String outputPath) {
      this.status = status;
      this.timeStamp = timeStamp;
      this.sourcePath = sourcePath;
      this.outputPath = outputPath;
    }

    @Override
    public boolean equals(@Nullable Object o) {
      if (this == o) {
        return true;
      }
      if (!(o instanceof GraphQLGeneratedSourceStateItem that)) {
        return false;
      }
      return timeStamp == that.timeStamp &&
             status == that.status &&
             Objects.equals(sourcePath, that.sourcePath) &&
             Objects.equals(outputPath, that.outputPath);
    }

    @Override
    public int hashCode() {
      return Objects.hash(status, timeStamp, sourcePath, outputPath);
    }

    @Override
    public String toString() {
      return "GraphQLGeneratedSourceStateItem(status=" + status +
             ", timeStamp=" + timeStamp +
             ", sourcePath=" + sourcePath +
             ", outputPath=" + outputPath + ")";
    }
  }

  private static final class GeneratedEntriesMapping {
    private final ReentrantLock myLock = new ReentrantLock();
    private final Map<Source, GeneratedEntry> myGeneratedFiles = new LinkedHashMap<>(); // lock
    private final Map<VirtualFile, Source> myReverseMappings = new LinkedHashMap<>(); // lock

    public @Nullable GeneratedEntry get(Source source) {
      myLock.lock();
      try {
        return myGeneratedFiles.get(source);
      }
      finally {
        myLock.unlock();
      }
    }

    public @Nullable Source get(VirtualFile file) {
      myLock.lock();
      try {
        return myReverseMappings.get(file);
      }
      finally {
        myLock.unlock();
      }
    }

    public void set(Source source, GeneratedEntry entry) {
      myLock.lock();
      try {
        myGeneratedFiles.put(source, entry);
        VirtualFile output = entry.getOutput();
        if (output != null) {
          myReverseMappings.put(output, source);
        }
      }
      finally {
        myLock.unlock();
      }
    }

    public void remove(Source source, GeneratedEntry entry) {
      myLock.lock();
      try {
        myGeneratedFiles.remove(source, entry);
        VirtualFile output = entry.getOutput();
        if (output != null) {
          myReverseMappings.remove(output, source);
        }
      }
      finally {
        myLock.unlock();
      }
    }

    public void clear() {
      myLock.lock();
      try {
        myGeneratedFiles.clear();
        myReverseMappings.clear();
      }
      finally {
        myLock.unlock();
      }
    }

    public Map<Source, GeneratedEntry> getAll() {
      myLock.lock();
      try {
        return new LinkedHashMap<>(myGeneratedFiles);
      }
      finally {
        myLock.unlock();
      }
    }

    public void replaceAll(Map<Source, GeneratedEntry> entries) {
      myLock.lock();
      try {
        myGeneratedFiles.clear();
        myReverseMappings.clear();

        entries.forEach((source, entry) -> {
          myGeneratedFiles.put(source, entry);
          VirtualFile output = entry.getOutput();
          if (output != null) {
            myReverseMappings.put(output, source);
          }
        });
      }
      finally {
        myLock.unlock();
      }
    }
  }
}
