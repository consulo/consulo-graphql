package com.intellij.lang.jsgraphql.ide.config.scope;

import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ServiceAPI;
import consulo.annotation.component.ServiceImpl;
import consulo.application.Application;
import consulo.application.util.CachedValue;
import consulo.application.util.CachedValueProvider;
import consulo.application.util.CachedValuesManager;
import consulo.logging.Logger;
import consulo.project.Project;
import consulo.util.io.FileUtil;
import consulo.util.lang.Comparing;
import consulo.util.lang.Pair;
import consulo.util.lang.StringUtil;
import consulo.virtualFileSystem.VirtualFile;
import consulo.virtualFileSystem.VirtualFileManager;
import consulo.virtualFileSystem.util.VirtualFileUtil;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.jspecify.annotations.Nullable;

import java.io.File;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.PatternSyntaxException;

@ServiceAPI(ComponentScope.PROJECT)
@ServiceImpl
@Singleton
public final class GraphQLConfigGlobMatcher {
  private static final Logger LOG = Logger.getInstance(GraphQLConfigGlobMatcher.class);

  public static GraphQLConfigGlobMatcher getInstance(Project project) {
    return project.getInstance(GraphQLConfigGlobMatcher.class);
  }

  private final CachedValue<Map<Pair<String, String>, Boolean>> matchResults;

  private final Map<String, PathMatcher> matchers = new ConcurrentHashMap<>();

  @Inject
  public GraphQLConfigGlobMatcher(Project project) {
    matchResults = CachedValuesManager.getManager(project).createCachedValue(() -> CachedValueProvider.Result.create(
      new ConcurrentHashMap<>(),
      VirtualFileManager.VFS_STRUCTURE_MODIFICATIONS
    ));
  }

  public boolean matches(VirtualFile file, String pattern, VirtualFile context) {
    String rawPath = isAbsolutePattern(pattern) ? file.getPath() : findRelativePath(context, file, File.separatorChar);
    String path = rawPath != null ? FileUtil.toCanonicalPath(rawPath) : null;

    String glob = FileUtil.toCanonicalPath(pattern);
    boolean result = matches(path, glob);
    if (LOG.isTraceEnabled()) {
      LOG.trace("path=" + file.getPath() + ", pattern=" + pattern + ", context=" + context.getPath() + ", result=" + result);
    }
    return result;
  }

  private boolean isAbsolutePattern(String string) {
    if (Application.get().isUnitTestMode()) {
      return string.startsWith("/");
    }

    return FileUtil.isAbsolute(string);
  }

  private boolean matches(@Nullable String path, @Nullable String glob) {
    if (StringUtil.isEmptyOrSpaces(path) || StringUtil.isEmptyOrSpaces(glob)) {
      return false;
    }

    return matchResults.getValue().computeIfAbsent(Pair.create(path, glob), key -> {
      try {
        return getOrCreateMatcher(key.getSecond()).matches(Path.of(key.getFirst()));
      }
      catch (Exception e) {
        LOG.warn("path=" + key.getFirst() + ", glob=" + key.getSecond(), e);
        return false;
      }
    });
  }

  private PathMatcher getOrCreateMatcher(String glob) {
    PathMatcher cached = matchers.get(glob);
    if (cached != null) {
      return cached;
    }

    PathMatcher matcher = getPathMatcher(glob);
    PathMatcher existing = matchers.putIfAbsent(glob, matcher);
    return existing != null ? existing : matcher;
  }

  private static @Nullable String findRelativePath(VirtualFile src, VirtualFile dst, char separatorChar) {
    if (!src.getFileSystem().equals(dst.getFileSystem())) {
      return null;
    }

    if (!src.isDirectory()) {
      src = src.getParent();
      if (src == null) return null;
    }

    VirtualFile commonAncestor = VirtualFileUtil.getCommonAncestor(src, dst);
    if (commonAncestor == null) return null;

    StringBuilder buffer = new StringBuilder();

    if (!Comparing.equal(src, commonAncestor)) {
      while (!Comparing.equal(src, commonAncestor)) {
        buffer.append("..").append(separatorChar);
        src = src.getParent();
      }
    }

    buffer.append(VirtualFileUtil.getRelativePath(dst, commonAncestor, separatorChar));

    if (StringUtil.endsWithChar(buffer, separatorChar)) {
      buffer.setLength(buffer.length() - 1);
    }

    return buffer.toString();
  }

  private static PathMatcher getPathMatcher(String globPattern) {
    List<String> patterns = transformIntoJdkFriendlyGlobs(StringUtil.trimStart(globPattern, "glob:"));

    List<PathMatcher> matchers = new ArrayList<>();
    for (String it : patterns) {
      try {
        matchers.add(FileSystems.getDefault().getPathMatcher("glob:" + it));
      }
      catch (PatternSyntaxException ignored) {
      }
    }

    if (matchers.size() == 1) {
      return matchers.get(0);
    }
    return path -> {
      for (PathMatcher matcher : matchers) {
        if (matcher.matches(path)) {
          return true;
        }
      }
      return false;
    };
  }

  private static List<String> transformIntoJdkFriendlyGlobs(String globPattern) {
    int braceIndex = globPattern.indexOf('{');
    String globBeforeBrace = braceIndex == -1 ? globPattern : globPattern.substring(0, braceIndex);
    String globTail = globPattern.substring(globBeforeBrace.length());
    String fixedGlobBeforeBrace = globBeforeBrace.replace("**/", "{**/,}");

    List<String> result = new ArrayList<>();
    result.add(fixedGlobBeforeBrace + globTail);

    int globstarIndex = globTail.indexOf("**/");
    int globstarsInTail = 0;
    while (globstarIndex >= 0) {
      globstarsInTail++;
      result.add(fixedGlobBeforeBrace + globTail.substring(0, globstarIndex) + globTail.substring(globstarIndex + "**/".length()));
      globstarIndex = globTail.indexOf("**/", globstarIndex + 1);
    }

    if (globstarsInTail > 1) {
      result.add(fixedGlobBeforeBrace + globTail.replace("**/", ""));
    }

    return result;
  }
}
