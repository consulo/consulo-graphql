/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.schema;

import com.intellij.lang.jsgraphql.ide.injection.GraphQLInjectedLanguage;
import com.intellij.lang.jsgraphql.ide.resolve.GraphQLScopeDependency;
import com.intellij.lang.jsgraphql.psi.GraphQLFile;
import com.intellij.lang.jsgraphql.psi.GraphQLFragmentDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLOperationDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLTypeSystemDefinition;
import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ServiceAPI;
import consulo.annotation.component.ServiceImpl;
import consulo.application.Application;
import consulo.application.util.concurrent.AppExecutorUtil;
import consulo.component.util.CompositeModificationTracker;
import consulo.component.util.ModificationTracker;
import consulo.disposer.Disposable;
import consulo.language.editor.DaemonCodeAnalyzer;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFile;
import consulo.language.psi.PsiLanguageInjectionHost;
import consulo.language.psi.PsiManager;
import consulo.language.psi.event.PsiTreeChangeAdapter;
import consulo.language.psi.event.PsiTreeChangeEvent;
import consulo.language.psi.util.PsiTreeUtil;
import consulo.logging.Logger;
import consulo.project.Project;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.jspecify.annotations.Nullable;

import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Tracks PSI changes that can affect declared GraphQL schemas.
 * For configuration only changes use {@link com.intellij.lang.jsgraphql.ide.config.GraphQLConfigProvider},
 * for scope changes use broader {@link GraphQLScopeDependency}.
 */
@ServiceAPI(ComponentScope.PROJECT)
@ServiceImpl
@Singleton
public final class GraphQLSchemaContentTracker implements Disposable, ModificationTracker {

  private static final Logger LOG = Logger.getInstance(GraphQLSchemaContentTracker.class);

  private static final int EVENT_PUBLISH_TIMEOUT = 500;

  public static GraphQLSchemaContentTracker getInstance(Project project) {
    return project.getInstance(GraphQLSchemaContentTracker.class);
  }

  private final Project project;

  private final Object changeNotificationLock = new Object();
  private @Nullable ScheduledFuture<?> changeNotification;

  private final CompositeModificationTracker modificationTracker;

  @Inject
  public GraphQLSchemaContentTracker(Project project) {
    this.project = project;
    modificationTracker = new CompositeModificationTracker(GraphQLScopeDependency.getInstance(project));

    PsiManager.getInstance(project).addPsiTreeChangeListener(new PsiChangeListener(), this);
  }

  public void update() {
    if (LOG.isTraceEnabled()) {
      LOG.trace(new Throwable("GraphQL schema cache invalidated"));
    }

    if (Application.get().isUnitTestMode()) {
      updateModificationTracker();
      return;
    }

    synchronized (changeNotificationLock) {
      if (changeNotification != null) {
        changeNotification.cancel(false);
      }
      changeNotification = AppExecutorUtil.getAppScheduledExecutorService()
        .schedule(this::notifySchemaContentChanged, EVENT_PUBLISH_TIMEOUT, TimeUnit.MILLISECONDS);
    }
  }

  private void notifySchemaContentChanged() {
    if (project.isDisposed()) {
      return;
    }
    updateModificationTracker();
    project.getMessageBus().syncPublisher(GraphQLSchemaContentChangeListener.class).onSchemaChanged();
    DaemonCodeAnalyzer.getInstance(project).restart("GraphQLSchemaContentTracker");
  }

  private void updateModificationTracker() {
    modificationTracker.incModificationCount();
  }

  @Override
  public long getModificationCount() {
    return modificationTracker.getModificationCount();
  }

  @Override
  public void dispose() {
    synchronized (changeNotificationLock) {
      if (changeNotification != null) {
        changeNotification.cancel(false);
        changeNotification = null;
      }
    }
  }

  /**
   * always consider the schema changed when editing an endpoint file
   * change in injection target
   * ignore the generic event which fires for all other cases above
   * if it's not the generic case, children have been replaced, e.g. using the commenter
   */
  private final class PsiChangeListener extends PsiTreeChangeAdapter {
    private void checkForSchemaChange(PsiTreeChangeEvent event) {
      if (project.isDisposed()) {
        return;
      }

      if (event.getFile() instanceof GraphQLFile) {
        if (affectsGraphQLSchema(event)) {
          update();
        }
      }

      // TODO: check if it works as expected, looks like event.parent is not enough
      if (event.getParent() instanceof PsiLanguageInjectionHost) {
        GraphQLInjectedLanguage injectionHelper = GraphQLInjectedLanguage.forElement(event.getParent());
        if (injectionHelper != null && injectionHelper.isLanguageInjectionTarget(event.getParent())) {
          // change in injection target
          update();
        }
      }
    }

    @Override
    public void propertyChanged(PsiTreeChangeEvent event) {
      checkForSchemaChange(event);
    }

    @Override
    public void childAdded(PsiTreeChangeEvent event) {
      checkForSchemaChange(event);
    }

    @Override
    public void childRemoved(PsiTreeChangeEvent event) {
      checkForSchemaChange(event);
    }

    @Override
    public void childMoved(PsiTreeChangeEvent event) {
      checkForSchemaChange(event);
    }

    @Override
    public void childReplaced(PsiTreeChangeEvent event) {
      checkForSchemaChange(event);
    }

    @Override
    public void childrenChanged(PsiTreeChangeEvent event) {
      if (isFileLevelChange(event)) {
        if (event.getFile() instanceof GraphQLFile file && PsiTreeUtil.getChildOfType(file, GraphQLTypeSystemDefinition.class) != null) {
          update();
        }
        return;
      }
      checkForSchemaChange(event);
    }

    private static boolean isFileLevelChange(PsiTreeChangeEvent event) {
      return event.getParent() instanceof PsiFile &&
             event.getChild() == null &&
             event.getOldChild() == null &&
             event.getNewChild() == null;
    }

    /**
     * Evaluates whether the change event can affect the associated GraphQL schema
     *
     * @param event the event that occurred
     * @return true if the change can affect the declared schema
     */
    private boolean affectsGraphQLSchema(PsiTreeChangeEvent event) {
      if (PsiTreeChangeEvent.PROP_FILE_NAME.equals(event.getPropertyName()) ||
          PsiTreeChangeEvent.PROP_DIRECTORY_NAME.equals(event.getPropertyName())) {
        // renamed and moves are likely to affect schema blobs etc.
        return true;
      }
      PsiElement[] elements = {event.getParent(), event.getChild(), event.getNewChild(), event.getOldChild()};
      for (PsiElement element : elements) {
        if (element == null) {
          continue;
        }

        PsiElement containingDeclaration =
          PsiTreeUtil.getNonStrictParentOfType(element, GraphQLOperationDefinition.class, GraphQLFragmentDefinition.class);

        if (containingDeclaration != null) {
          // edits inside query, mutation, subscription, fragment etc. don't affect the schema
          return false;
        }
      }
      // fallback to assume the schema can be affected by the edit
      return true;
    }
  }
}
