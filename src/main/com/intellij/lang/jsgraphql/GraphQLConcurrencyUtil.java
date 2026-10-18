package com.intellij.lang.jsgraphql;

import consulo.application.Application;
import consulo.application.ApplicationManager;
import consulo.application.progress.ProgressManager;
import consulo.component.ProcessCanceledException;
import consulo.logging.Logger;
import consulo.ui.ModalityState;
import org.jspecify.annotations.Nullable;

import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public final class GraphQLConcurrencyUtil {
  private static final Logger LOG = Logger.getInstance(GraphQLConcurrencyUtil.class);

  private static final long QUOTA_MS = 10;

  private GraphQLConcurrencyUtil() {
  }

  public static Executor inEdt() {
    return inEdt(null);
  }

  public static Executor inEdt(@Nullable ModalityState modalityState) {
    return runnable -> runInEdt(modalityState, runnable);
  }

  public static Executor inWriteAction() {
    return inWriteAction(null);
  }

  public static Executor inWriteAction(@Nullable ModalityState modalityState) {
    return runnable -> runInEdt(modalityState, () -> ApplicationManager.getApplication().runWriteAction(runnable));
  }

  private static void runInEdt(@Nullable ModalityState modalityState, Runnable runnable) {
    Application application = ApplicationManager.getApplication();
    if (application.isDispatchThread() && modalityState == null) {
      runnable.run();
    }
    else {
      application.invokeLater(runnable, modalityState != null ? modalityState : application.getDefaultModalityState());
    }
  }

  public static boolean isCancellation(@Nullable Throwable error) {
    if (error instanceof ExecutionException) {
      return error.getCause() != null && isCancellation(error.getCause());
    }

    return error instanceof CancellationException || error instanceof ProcessCanceledException || error instanceof InterruptedException;
  }

  public static void executeOnPooledThread(Runnable runnable) {
    Application app = ApplicationManager.getApplication();
    if (app.isUnitTestMode()) {
      app.invokeLater(runnable, app.getDefaultModalityState());
    }
    else {
      app.executeOnPooledThread(runnable);
    }
  }

  public static <T> @Nullable T awaitFuture(Future<T> future, long timeoutMills) {
    if (ApplicationManager.getApplication().isDispatchThread() &&
        !ApplicationManager.getApplication().isHeadlessEnvironment()) {
      LOG.error("Await future on EDT may cause a deadlock");
      return null;
    }

    ProgressManager.checkCanceled();

    try {
      if (future.isDone()) {
        return future.get();
      }

      long totalWait = timeoutMills;
      while (timeoutMills < 0 || totalWait > 0) {
        try {
          return future.get(QUOTA_MS, TimeUnit.MILLISECONDS);
        }
        catch (TimeoutException ignored) {
        }
        catch (ExecutionException e) {
          if (!(e.getCause() instanceof CancellationException) && !(e.getCause() instanceof ProcessCanceledException)) {
            LOG.info("Awaiting future failed with exception", e);
          }
          return null;
        }
        catch (CancellationException | InterruptedException ignored) {
          return null;
        }
        totalWait -= QUOTA_MS;

        ProgressManager.checkCanceled();
      }

      if (future.isDone()) {
        return future.get();
      }
      else if (timeoutMills != 0L) {
        LOG.debug("Timeout waiting for " + timeoutMills + " ms");
      }
    }
    catch (ProcessCanceledException e) {
      throw e;
    }
    catch (Exception ignored) {
    }

    return null;
  }
}
