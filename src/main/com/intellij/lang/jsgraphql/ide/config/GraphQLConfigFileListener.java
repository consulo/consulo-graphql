package com.intellij.lang.jsgraphql.ide.config;

import com.intellij.lang.jsgraphql.ide.config.model.GraphQLConfig;
import consulo.application.progress.ProgressManager;
import consulo.project.Project;
import consulo.virtualFileSystem.VirtualFile;
import consulo.virtualFileSystem.event.AsyncFileListener;
import consulo.virtualFileSystem.event.VFileCreateEvent;
import consulo.virtualFileSystem.event.VFileEvent;
import consulo.virtualFileSystem.event.VFilePropertyChangeEvent;
import consulo.virtualFileSystem.util.VirtualFileUtil;
import org.jspecify.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class GraphQLConfigFileListener implements AsyncFileListener {
  private final Project project;

  public GraphQLConfigFileListener(Project project) {
    this.project = project;
  }

  @Override
  public @Nullable ChangeApplier prepareChange(List<? extends VFileEvent> events) {
    boolean configurationsChanged = false;
    Set<VirtualFile> watchedDirs = collectWatchedDirectories();

    for (VFileEvent event : events) {
      ProgressManager.checkCanceled();
      if (configurationsChanged) break;

      if (event instanceof VFileCreateEvent createEvent) {
        if (GraphQLConfigConstants.CONFIG_NAMES.contains(createEvent.getChildName())) {
          configurationsChanged = true;
        }
        continue;
      }

      VirtualFile file = event.getFile();
      if (file == null) continue;
      if (file.isDirectory()) {
        if (watchedDirs.contains(file) || watchedDirs.stream().anyMatch(it -> VirtualFileUtil.isAncestor(file, it, true))) {
          configurationsChanged = true;
        }
      }
      else {
        if (event instanceof VFilePropertyChangeEvent propertyChangeEvent) {
          if (VirtualFile.PROP_NAME.equals(propertyChangeEvent.getPropertyName())) {
            if (propertyChangeEvent.getNewValue() instanceof String newValue && GraphQLConfigConstants.CONFIG_NAMES.contains(newValue) ||
                propertyChangeEvent.getOldValue() instanceof String oldValue && GraphQLConfigConstants.CONFIG_NAMES.contains(oldValue)
            ) {
              configurationsChanged = true;
            }
          }
        }
        else {
          if (GraphQLConfigConstants.CONFIG_NAMES.contains(file.getName())) {
            configurationsChanged = true;
          }
        }
      }
    }

    return configurationsChanged ? new ChangeApplier() {
      @Override
      public void afterVfsChange() {
        GraphQLConfigProvider.getInstance(project).scheduleConfigurationReload();
      }
    } : null;
  }

  private Set<VirtualFile> collectWatchedDirectories() {
    Set<VirtualFile> result = new HashSet<>();
    for (GraphQLConfig config : GraphQLConfigProvider.getInstance(project).getAllConfigs(false)) {
      VirtualFile dir = config.getDir();
      if (dir.isDirectory()) {
        result.add(dir);
      }
    }
    return result;
  }
}
