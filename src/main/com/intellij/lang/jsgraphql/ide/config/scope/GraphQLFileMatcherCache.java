package com.intellij.lang.jsgraphql.ide.config.scope;

import com.intellij.lang.jsgraphql.ide.resolve.GraphQLScopeDependency;
import consulo.application.util.CachedValue;
import consulo.application.util.CachedValueProvider;
import consulo.application.util.CachedValuesManager;
import consulo.project.Project;
import consulo.virtualFileSystem.VirtualFile;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Predicate;

/**
 * It is recommended to use this class instead of a standard Map<VirtualFile, Boolean?>
 * due to the potential for a large number of files in a project.
 */
public final class GraphQLFileMatcherCache {
  public static CachedValue<GraphQLFileMatcherCache> newInstance(Project project, Object... dependencies) {
    return CachedValuesManager.getManager(project).createCachedValue(() -> {
      Object[] allDependencies = new Object[dependencies.length + 1];
      allDependencies[0] = GraphQLScopeDependency.getInstance(project);
      System.arraycopy(dependencies, 0, allDependencies, 1, dependencies.length);
      return CachedValueProvider.Result.create(new GraphQLFileMatcherCache(), allDependencies);
    });
  }

  private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();
  private final Set<VirtualFile> matchingFiles = new HashSet<>(); // lock
  private final Set<VirtualFile> excludedFiles = new HashSet<>(); // lock

  public boolean match(VirtualFile virtualFile, Predicate<VirtualFile> matcher) {
    Match status = getMatchResult(virtualFile);
    if (status != Match.UNKNOWN) {
      return status == Match.MATCHING;
    }

    return cacheResult(virtualFile, matcher.test(virtualFile)) == Match.MATCHING;
  }

  private Match getMatchResult(VirtualFile virtualFile) {
    lock.readLock().lock();
    try {
      if (matchingFiles.contains(virtualFile)) {
        return Match.MATCHING;
      }
      else if (excludedFiles.contains(virtualFile)) {
        return Match.EXCLUDED;
      }
      else {
        return Match.UNKNOWN;
      }
    }
    finally {
      lock.readLock().unlock();
    }
  }

  private Match cacheResult(VirtualFile virtualFile, boolean isMatching) {
    lock.writeLock().lock();
    try {
      // need to re-check to prevent races
      Match concurrentMatch = getMatchResult(virtualFile);

      if (concurrentMatch != Match.UNKNOWN) {
        return concurrentMatch;
      }
      else if (isMatching) {
        matchingFiles.add(virtualFile);
        return Match.MATCHING;
      }
      else {
        excludedFiles.add(virtualFile);
        return Match.EXCLUDED;
      }
    }
    finally {
      lock.writeLock().unlock();
    }
  }

  public enum Match {
    UNKNOWN,
    MATCHING,
    EXCLUDED,
  }
}
