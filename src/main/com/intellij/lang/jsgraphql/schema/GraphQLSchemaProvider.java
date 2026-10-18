/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.schema;

import com.intellij.lang.jsgraphql.GraphQLConcurrencyUtil;
import com.intellij.lang.jsgraphql.GraphQLFileType;
import com.intellij.lang.jsgraphql.ide.resolve.GraphQLScopeProvider;
import com.intellij.lang.jsgraphql.ide.search.GraphQLPsiSearchHelper;
import com.intellij.lang.jsgraphql.schema.builder.GraphQLCompositeRegistry;
import com.intellij.lang.jsgraphql.types.GraphQLException;
import com.intellij.lang.jsgraphql.types.schema.GraphQLObjectType;
import com.intellij.lang.jsgraphql.types.schema.GraphQLSchema;
import com.intellij.lang.jsgraphql.types.schema.idl.TypeDefinitionRegistry;
import com.intellij.lang.jsgraphql.types.schema.idl.UnExecutableSchemaGenerator;
import com.intellij.lang.jsgraphql.types.schema.validation.InvalidSchemaException;
import com.intellij.lang.jsgraphql.types.schema.validation.SchemaValidationError;
import com.intellij.lang.jsgraphql.types.schema.validation.SchemaValidator;
import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ServiceAPI;
import consulo.annotation.component.ServiceImpl;
import consulo.application.Application;
import consulo.application.ReadAction;
import consulo.application.progress.EmptyProgressIndicator;
import consulo.application.progress.ProgressIndicator;
import consulo.application.progress.ProgressManager;
import consulo.application.util.concurrent.AppExecutorUtil;
import consulo.application.util.registry.Registry;
import consulo.component.ProcessCanceledException;
import consulo.disposer.Disposable;
import consulo.language.editor.DaemonCodeAnalyzer;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFile;
import consulo.language.psi.PsiManager;
import consulo.language.psi.scope.GlobalSearchScope;
import consulo.language.psi.search.FileTypeIndex;
import consulo.logging.Logger;
import consulo.project.Project;
import consulo.util.collection.ContainerUtil;
import consulo.util.lang.lazy.LazyValue;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Supplier;

@ServiceAPI(ComponentScope.PROJECT)
@ServiceImpl
@Singleton
public final class GraphQLSchemaProvider implements Disposable {
  private static final long BUILD_TIMEOUT_MS = 500L;

  /**
   * GitHub schema evaluation takes approximately 1 second in total for both type definitions and the schema combined.
   * If it exceeds the specified time limit, it indicates a serious issue with the code and not the timeout itself.
   */
  private static final long BUILD_TIMEOUT_TESTS_MS = 3000L;

  private static final Logger LOG = Logger.getInstance(GraphQLSchemaProvider.class);

  public static GraphQLSchemaProvider getInstance(Project project) {
    return project.getInstance(GraphQLSchemaProvider.class);
  }

  private final Project project;

  // can throw PCE, so we need to postpone initialization not to break the plugin class loading
  private final Supplier<GraphQLSchema> emptySchema = LazyValue.atomicNotNull(
    () -> GraphQLSchema.newSchema().query(GraphQLObjectType.newObject().name("Query").build()).build()
  );

  private final Supplier<GraphQLSchemaInfo> emptySchemaInfo = LazyValue.atomicNotNull(
    () -> new GraphQLSchemaInfo(emptySchema.get(), Collections.emptyList(), new GraphQLRegistryInfo(new TypeDefinitionRegistry(), false))
  );

  private final ConcurrentHashMap<GlobalSearchScope, SchemaComputation> scopeToTask = new ConcurrentHashMap<>();
  private final ConcurrentMap<GlobalSearchScope, SchemaEntry> scopeToSchemaCache = ContainerUtil.createConcurrentSoftKeySoftValueMap();

  @Inject
  public GraphQLSchemaProvider(Project project) {
    this.project = project;
  }

  public GraphQLSchemaInfo getSchemaInfo(@Nullable PsiElement context) {
    GlobalSearchScope scope = ReadAction.compute(() -> GraphQLScopeProvider.getInstance(project).getResolveScope(context, true));
    return getSchemaInfo(scope);
  }

  public GraphQLSchemaInfo getSchemaInfo(GlobalSearchScope scope) {
    return getFromCacheOrSchedule(scope);
  }

  public GraphQLSchemaInfo getCachedSchemaInfo(@Nullable PsiElement context) {
    GlobalSearchScope scope = ReadAction.compute(() -> GraphQLScopeProvider.getInstance(project).getResolveScope(context, true));
    return getCachedSchemaInfo(scope);
  }

  public GraphQLSchemaInfo getCachedSchemaInfo(GlobalSearchScope scope) {
    return getFromCacheOrSchedule(scope, false);
  }

  private GraphQLSchemaInfo getFromCacheOrSchedule(GlobalSearchScope scope) {
    return getFromCacheOrSchedule(scope, true);
  }

  private GraphQLSchemaInfo getFromCacheOrSchedule(GlobalSearchScope scope, boolean wait) {
    long currentModificationStamp = GraphQLSchemaContentTracker.getInstance(project).getModificationCount();

    SchemaEntry currentSchemaEntry = scopeToSchemaCache.get(scope);
    if (currentSchemaEntry != null && currentSchemaEntry.modificationStamp == currentModificationStamp) {
      if (LOG.isTraceEnabled()) {
        LOG.trace("Schema from cache returned (scope=" + getScopeId(scope) + ", stamp=" + currentModificationStamp + ")");
      }
      return currentSchemaEntry.schemaInfo;
    }

    GraphQLSchemaInfo fallbackSchema = currentSchemaEntry != null ? currentSchemaEntry.schemaInfo : emptySchemaInfo.get();
    SchemaComputation computation = scheduleComputationIfNeeded(scope, currentModificationStamp);
    computation.ensureStarted();

    CompletableFuture<?> job = computation.getJob();
    if (job == null) {
      throw new IllegalStateException("Schema computation was not started (scope=" + getScopeId(scope) +
                                      ", stamp=" + computation.startModificationStamp + ")");
    }
    try {
      GraphQLConcurrencyUtil.awaitFuture(job, wait ? getBuildTimeout() : 0);
    }
    catch (ProcessCanceledException e) {
      throw e;
    }
    catch (Exception e) {
      LOG.warn("Schema computation waiting completed with exception (scope=" + getScopeId(scope) +
               ", stamp=" + computation.startModificationStamp + ")", e);
    }

    SchemaEntry schemaEntry = scopeToSchemaCache.get(scope);
    return schemaEntry != null ? schemaEntry.schemaInfo : fallbackSchema;
  }

  private long getBuildTimeout() {
    if (Application.get().isUnitTestMode()) {
      return BUILD_TIMEOUT_TESTS_MS;
    }

    return Registry.intValue("graphql.schema.build.timeout", (int)BUILD_TIMEOUT_MS);
  }

  private SchemaComputation scheduleComputationIfNeeded(GlobalSearchScope scope, long currentModificationStamp) {
    SchemaComputation computation = scopeToTask.get(scope);
    if (computation != null) {
      CompletableFuture<?> job = computation.getJob();
      if (computation.startModificationStamp != currentModificationStamp || (job != null && computation.isCancelled())) {
        // cancel and start a new one
        if (job != null) {
          if (!job.isDone()) {
            if (LOG.isDebugEnabled()) {
              LOG.debug("Cancelling schema computation (scope=" + getScopeId(scope) + ", old=" + computation.startModificationStamp +
                        ", new=" + currentModificationStamp + ")");
            }
            computation.cancel();
          }
          else if (computation.isCancelled()) {
            if (LOG.isDebugEnabled()) {
              LOG.debug("Restarting already cancelled job (scope=" + getScopeId(scope) + ", stamp=" + currentModificationStamp + ")");
            }
          }
        }

        scopeToTask.remove(scope, computation);
        computation = null;
      }
      else {
        if (LOG.isDebugEnabled()) {
          LOG.debug("Join already in-progress schema computation (scope=" + getScopeId(scope) +
                    ", stamp=" + computation.startModificationStamp + ")");
        }
      }
    }

    if (computation == null) {
      SchemaComputation scheduledComputation = new SchemaComputation(scope, currentModificationStamp);
      SchemaComputation currentComputation = scopeToTask.putIfAbsent(scope, scheduledComputation);
      if (currentComputation != null) {
        // concurrently started a task already
        if (LOG.isDebugEnabled()) {
          LOG.debug("Concurrent schema computation (scope=" + getScopeId(scope) + ", old=" + currentModificationStamp +
                    ", new=" + currentComputation.startModificationStamp + ")");
        }
        computation = currentComputation;
      }
      else {
        if (LOG.isDebugEnabled()) {
          LOG.debug("New schema computation scheduled (scope=" + getScopeId(scope) + ", stamp=" + currentModificationStamp + ")");
        }
        computation = scheduledComputation;
      }
    }
    return computation;
  }

  private SchemaEntry computeSchema(GlobalSearchScope scope, long modificationStamp) {
    ProgressManager.checkCanceled();

    GraphQLRegistryInfo registryInfo = getRegistryInfo(scope, modificationStamp);
    GraphQLSchemaInfo schemaInfo;
    try {
      if (LOG.isDebugEnabled()) {
        LOG.debug("Schema build started (scope=" + getScopeId(scope) + ", stamp=" + modificationStamp + ")");
      }
      long start = System.nanoTime();
      GraphQLSchema schema = UnExecutableSchemaGenerator.makeUnExecutableSchema(registryInfo.getTypeDefinitionRegistry());
      Set<SchemaValidationError> validationErrors = new SchemaValidator().validateSchema(schema);
      List<GraphQLException> errors = validationErrors.isEmpty()
                                      ? Collections.emptyList()
                                      : List.of(new InvalidSchemaException(validationErrors));
      schemaInfo = new GraphQLSchemaInfo(schema, errors, registryInfo);
      long duration = (System.nanoTime() - start) / 1_000_000;
      LOG.info("Schema was built in " + duration + "ms (scope=" + getScopeId(scope) + ", stamp=" + modificationStamp + ")");
    }
    catch (ProcessCanceledException | CancellationException e) {
      LOG.info("Schema build cancelled (scope=" + getScopeId(scope) + ", stamp=" + modificationStamp + ")");
      throw e;
    }
    catch (Exception e) {
      LOG.error("Schema build error (scope=" + getScopeId(scope) + ", stamp=" + modificationStamp + "): ", e); // should never happen

      schemaInfo = new GraphQLSchemaInfo(
        emptySchema.get(),
        List.of(e instanceof GraphQLException graphQLException ? graphQLException : new GraphQLException(e)),
        registryInfo
      );
    }

    return new SchemaEntry(schemaInfo, modificationStamp);
  }

  /**
   * @param context pass null for a global scope
   * @return registry for provided scope
   */
  @SuppressWarnings("unused")
  private GraphQLRegistryInfo getRegistryInfo(@Nullable PsiElement context) {
    long currentModificationStamp = GraphQLSchemaContentTracker.getInstance(project).getModificationCount();
    return getRegistryInfo(GraphQLScopeProvider.getInstance(project).getResolveScope(context, true), currentModificationStamp);
  }

  private GraphQLRegistryInfo getRegistryInfo(GlobalSearchScope scope, long modificationStamp) {
    ProgressManager.checkCanceled();

    if (LOG.isDebugEnabled()) {
      LOG.debug("Registry build started (scope=" + getScopeId(scope) + ", stamp=" + modificationStamp + ")");
    }
    long start = System.nanoTime();
    GraphQLSchemaDocumentProcessor documentsProcessor = ReadAction.nonBlocking(() -> processSchemaDocuments(scope))
      .inSmartMode(project)
      .executeSynchronously();

    GraphQLCompositeRegistry compositeRegistry = new GraphQLCompositeRegistry();
    documentsProcessor.getDocuments().forEach(compositeRegistry::addFromDocument);
    GraphQLRegistryInfo registry = new GraphQLRegistryInfo(compositeRegistry.build(), documentsProcessor.isTooComplex());
    long duration = (System.nanoTime() - start) / 1_000_000;
    LOG.info("Registry was built in " + duration + "ms (scope=" + getScopeId(scope) + ", stamp=" + modificationStamp + ")");
    return registry;
  }

  private GraphQLSchemaDocumentProcessor processSchemaDocuments(GlobalSearchScope scope) {
    GraphQLSchemaDocumentProcessor processor = new GraphQLSchemaDocumentProcessor();

    FileTypeIndex.processFiles(
      GraphQLFileType.INSTANCE,
      file -> {
        PsiFile psiFile = PsiManager.getInstance(project).findFile(file);
        return psiFile != null ? processor.process(psiFile) : true;
      },
      GlobalSearchScope.getScopeRestrictedByFileTypes(scope, GraphQLFileType.INSTANCE)
    );

    if (!processor.isTooComplex()) {
      GraphQLPsiSearchHelper.getInstance(project).processInjectedGraphQLFiles(project, scope, processor);
    }

    return processor;
  }

  @Override
  public void dispose() {
    for (SchemaComputation computation : scopeToTask.values()) {
      computation.cancel();
    }
  }

  private final class SchemaComputation {
    private final GlobalSearchScope scope;
    private final long startModificationStamp;

    private final Object lock = new Object();
    private @Nullable CompletableFuture<?> job; // lock
    private final ProgressIndicator indicator = new EmptyProgressIndicator();

    private SchemaComputation(GlobalSearchScope scope, long startModificationStamp) {
      this.scope = scope;
      this.startModificationStamp = startModificationStamp;
    }

    void ensureStarted() {
      synchronized (lock) {
        if (job != null) {
          return;
        }
        else {
          indicator.start();
          job = CompletableFuture.runAsync(() -> ProgressManager.getInstance().runProcess(() -> {
            SchemaEntry schemaEntry = computeSchema(scope, startModificationStamp);

            ProgressManager.checkCanceled();
            scopeToSchemaCache.put(scope, schemaEntry);
            scopeToTask.remove(scope, this);

            PsiManager.getInstance(project).dropResolveCaches();
            if (!Application.get().isUnitTestMode()) {
              DaemonCodeAnalyzer.getInstance(project).restart("GraphQLSchemaProvider.SchemaComputation.ensureStarted");
            }
            project.getMessageBus().syncPublisher(GraphQLSchemaCacheChangeListener.class).onSchemaCacheChanged();
          }, indicator), AppExecutorUtil.getAppExecutorService()).whenComplete((result, error) -> {
            Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
            if (cause != null && !(cause instanceof ProcessCanceledException) && !(cause instanceof CancellationException)) {
              LOG.error("Schema computation failed (scope=" + getScopeId(scope) + ", stamp=" + startModificationStamp + ")", cause);
            }
          });
        }
      }
    }

    @Nullable
    CompletableFuture<?> getJob() {
      synchronized (lock) {
        return job;
      }
    }

    boolean isCancelled() {
      CompletableFuture<?> currentJob = getJob();
      return indicator.isCanceled() || (currentJob != null && currentJob.isCompletedExceptionally());
    }

    void cancel() {
      indicator.cancel();
    }
  }

  private static final class SchemaEntry {
    private final GraphQLSchemaInfo schemaInfo;
    private final long modificationStamp;

    private SchemaEntry(GraphQLSchemaInfo schemaInfo, long modificationStamp) {
      this.schemaInfo = schemaInfo;
      this.modificationStamp = modificationStamp;
    }
  }

  private static String getScopeId(GlobalSearchScope receiver) {
    return String.valueOf(receiver.hashCode());
  }
}
