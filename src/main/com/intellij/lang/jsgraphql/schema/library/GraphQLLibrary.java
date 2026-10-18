package com.intellij.lang.jsgraphql.schema.library;

import com.intellij.lang.jsgraphql.icons.GraphQLIcons;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import consulo.localize.LocalizeValue;
import consulo.navigation.ItemPresentation;
import consulo.ui.image.Image;
import consulo.virtualFileSystem.VirtualFile;
import consulo.virtualFileSystem.VirtualFileManager;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

public final class GraphQLLibrary implements ItemPresentation {
  private final GraphQLLibraryDescriptor descriptor;
  private final Set<String> rootUrls;

  public GraphQLLibrary(GraphQLLibraryDescriptor descriptor, Set<String> rootUrls) {
    this.descriptor = descriptor;
    this.rootUrls = rootUrls;
  }

  public GraphQLLibraryDescriptor getDescriptor() {
    return descriptor;
  }

  public Set<String> getRootUrls() {
    return rootUrls;
  }

  public Collection<VirtualFile> getSourceRoots() {
    VirtualFileManager virtualFileManager = VirtualFileManager.getInstance();
    Set<VirtualFile> sourceRoots = new LinkedHashSet<>();
    for (String url : rootUrls) {
      VirtualFile file = virtualFileManager.findFileByUrl(url);
      if (file != null && file.isValid()) {
        sourceRoots.add(file);
      }
    }
    return sourceRoots;
  }

  @Override
  public LocalizeValue getPresentableText() {
    return GraphQLLocalize.graphqlLibraryPrefix(descriptor.getDisplayName());
  }

  @Override
  public @Nullable String getLocationString() {
    return null;
  }

  @Override
  public Image getIcon() {
    return GraphQLIcons.Logos.GraphQL;
  }

  @Override
  public boolean equals(@Nullable Object o) {
    if (this == o) return true;
    if (!(o instanceof GraphQLLibrary that)) return false;
    return descriptor.equals(that.descriptor) && rootUrls.equals(that.rootUrls);
  }

  @Override
  public int hashCode() {
    return Objects.hash(descriptor, rootUrls);
  }

  @Override
  public String toString() {
    return "GraphQLLibrary(descriptor=" + descriptor + ", rootUrls=" + rootUrls + ")";
  }
}
