package com.intellij.lang.jsgraphql.schema.library;

import com.intellij.lang.jsgraphql.ide.resolve.GraphQLScopeDependency;
import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ServiceAPI;
import consulo.annotation.component.ServiceImpl;
import consulo.application.Application;
import consulo.application.ReadAction;
import consulo.component.ProcessCanceledException;
import consulo.language.editor.DaemonCodeAnalyzer;
import consulo.language.psi.scope.GlobalSearchScope;
import consulo.language.psi.stub.FileBasedIndex;
import consulo.logging.Logger;
import consulo.project.Project;
import consulo.util.io.PathUtil;
import consulo.util.io.URLUtil;
import consulo.util.lang.Couple;
import consulo.virtualFileSystem.NewVirtualFile;
import consulo.virtualFileSystem.StandardFileSystems;
import consulo.virtualFileSystem.VirtualFile;
import consulo.virtualFileSystem.VirtualFileManager;
import consulo.virtualFileSystem.util.VirtualFileUtil;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.jspecify.annotations.Nullable;

import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.stream.Collectors;

@ServiceAPI(ComponentScope.PROJECT)
@ServiceImpl
@Singleton
public final class GraphQLLibraryManager {
  private static final String DEFINITIONS_RESOURCE_DIR = "definitions";

  private static final Map<GraphQLLibraryDescriptor, String> BUNDLED_RESOURCE_PATHS = createBundledResourcePaths();

  private static final Set<String> BUNDLED_LIBRARIES_IDS =
    BUNDLED_RESOURCE_PATHS.keySet().stream().map(GraphQLLibraryDescriptor::getIdentifier).collect(Collectors.toSet());

  private static Map<GraphQLLibraryDescriptor, String> createBundledResourcePaths() {
    Map<GraphQLLibraryDescriptor, String> paths = new LinkedHashMap<>();
    paths.put(GraphQLBundledLibraryTypes.SPECIFICATION, "Specification.graphql");
    paths.put(GraphQLBundledLibraryTypes.RELAY, "Relay.graphql");
    paths.put(GraphQLBundledLibraryTypes.FEDERATION, "Federation.graphql");
    paths.put(GraphQLBundledLibraryTypes.APOLLO_KOTLIN, "ApolloKotlin.graphql");
    return paths;
  }

  private static final Logger LOG = Logger.getInstance(GraphQLLibraryManager.class);

  private static volatile @Nullable Map<GraphQLLibraryDescriptor, VirtualFile> ourBundledLibraryFiles;

  public static GraphQLLibraryManager getInstance(Project project) {
    return project.getInstance(GraphQLLibraryManager.class);
  }

  public static GraphQLLibraryManager getInstanceAsync(Project project) {
    return getInstance(project);
  }

  private final Project project;

  private final Map<GraphQLLibraryDescriptor, GraphQLLibrary> bundledLibraries = new ConcurrentHashMap<>();
  private final Map<String, GraphQLLibrary> externalLibraries = new ConcurrentHashMap<>();
  private final Map<String, GraphQLLibrary> attachedLibraries = new ConcurrentHashMap<>();

  private volatile boolean shouldInitializeLibraries = !Application.get().isUnitTestMode();

  @Inject
  public GraphQLLibraryManager(Project project) {
    this.project = project;
  }

  public void enableLibraries(boolean enabled) {
    shouldInitializeLibraries = enabled;
  }

  /**
   * Registers an external GraphQL library.
   * If a library with the same identifier is already registered,
   * it will be replaced with the new library.
   *
   * @param library The external GraphQL library to register, containing its descriptor and set of root URLs.
   */
  public void registerExternalLibrary(GraphQLLibrary library) {
    if (!shouldInitializeLibraries) {
      return;
    }

    if (isBundledLibrary(library)) {
      LOG.error("Trying to replace bundled GraphQL library with identifier: " + library.getDescriptor().getIdentifier());
      return;
    }

    externalLibraries.put(library.getDescriptor().getIdentifier(), library);
    attachLibrary(library);
  }

  /**
   * If the specified library is not currently registered, a warning message is logged.
   * Otherwise, the library is removed from the list of external libraries and detached.
   *
   * @param library The external GraphQL library to unregister, containing its descriptor and set of root URLs.
   */
  public void unregisterExternalLibrary(GraphQLLibrary library) {
    if (!shouldInitializeLibraries) {
      return;
    }

    if (externalLibraries.get(library.getDescriptor().getIdentifier()) == null) {
      LOG.warn("Library with id '" + library.getDescriptor().getIdentifier() + "' is not registered");
      return;
    }
    externalLibraries.remove(library.getDescriptor().getIdentifier());
    detachLibrary(library);
  }

  /**
   * Synchronizes GraphQL libraries in the workspace.
   * <p>
   * This method fetches all available libraries (both bundled and external) and filters them based
   * on their enabled state for the current project.
   * It subsequently updates the attached libraries with those that are available.
   * <p>
   * The synchronization is skipped in unit test mode if library initialization is disabled.
   * After synchronization, the roots of the attached libraries are indexed through {@link GraphQLLibraryIndexContributor}.
   *
   * @see #getOrCreateLibraries
   * @see #updateLibrariesWorkspaceModel
   */
  public void syncLibraries() {
    if (!shouldInitializeLibraries) {
      return;
    }

    List<GraphQLLibrary> libraries = getOrCreateLibraries();
    if (LOG.isDebugEnabled()) {
      LOG.debug("GraphQL libraries to sync:\n" + libraries.stream().map(String::valueOf).collect(Collectors.joining("\n")));
    }
    List<GraphQLLibrary> availableLibraries = new ArrayList<>();
    for (GraphQLLibrary library : libraries) {
      if (ReadAction.compute(() -> library.getDescriptor().isEnabled(project))) {
        availableLibraries.add(library);
      }
    }
    updateLibrariesWorkspaceModel(availableLibraries);
  }

  private boolean isBundledLibrary(GraphQLLibrary library) {
    return BUNDLED_LIBRARIES_IDS.contains(library.getDescriptor().getIdentifier());
  }

  public Collection<GraphQLLibrary> getLibraries(GraphQLLibraryAttachmentScope... attachmentScopes) {
    List<GraphQLLibrary> result = new ArrayList<>();
    List<GraphQLLibraryAttachmentScope> scopes = Arrays.asList(attachmentScopes);
    for (Collection<GraphQLLibrary> libraries : List.of(bundledLibraries.values(), externalLibraries.values())) {
      for (GraphQLLibrary library : libraries) {
        if (scopes.contains(library.getDescriptor().getAttachmentScope()) && library.getDescriptor().isEnabled(project)) {
          result.add(library);
        }
      }
    }
    return result;
  }

  public Collection<GraphQLLibrary> getLibraries() {
    return getLibraries(GraphQLLibraryAttachmentScope.ALL);
  }

  public Collection<VirtualFile> getLibraryRoots(GraphQLLibraryAttachmentScope... attachmentScopes) {
    Set<VirtualFile> roots = new LinkedHashSet<>();
    for (GraphQLLibrary library : getLibraries(attachmentScopes)) {
      roots.addAll(library.getSourceRoots());
    }
    return roots;
  }

  public Collection<VirtualFile> getLibraryRoots() {
    return getLibraryRoots(GraphQLLibraryAttachmentScope.ALL);
  }

  /**
   * @return the roots of the libraries attached to the project, indexed through {@link GraphQLLibraryIndexContributor}
   */
  public Set<VirtualFile> getAttachedLibraryRoots() {
    Set<VirtualFile> roots = new LinkedHashSet<>();
    for (GraphQLLibrary library : attachedLibraries.values()) {
      roots.addAll(library.getSourceRoots());
    }
    return roots;
  }

  private List<GraphQLLibrary> getOrCreateLibraries() {
    List<GraphQLLibrary> libraries = new ArrayList<>();
    for (GraphQLLibraryDescriptor descriptor : BUNDLED_RESOURCE_PATHS.keySet()) {
      GraphQLLibrary library = getOrCreateLibrary(descriptor);
      if (library != null) {
        libraries.add(library);
      }
    }
    libraries.addAll(externalLibraries.values());
    return libraries;
  }

  private void updateLibrariesWorkspaceModel(Collection<GraphQLLibrary> libraries) {
    if (LOG.isDebugEnabled()) {
      LOG.debug("Attaching GraphQL libraries:\n" + libraries.stream().map(String::valueOf).collect(Collectors.joining("\n")));
    }
    Set<VirtualFile> previousRoots;
    synchronized (attachedLibraries) {
      previousRoots = getAttachedLibraryRoots();
      attachedLibraries.clear();
      for (GraphQLLibrary library : libraries) {
        attachedLibraries.put(library.getDescriptor().getIdentifier(), library);
      }
    }
    librariesChanged(previousRoots);
  }

  public @Nullable GraphQLLibrary findLibrary(GraphQLLibraryDescriptor libraryDescriptor) {
    for (GraphQLLibrary library : getLibraries()) {
      if (library.getDescriptor().equals(libraryDescriptor)) {
        return library;
      }
    }
    return null;
  }

  public boolean isLibraryRoot(@Nullable VirtualFile virtualFile) {
    return virtualFile != null && getLibraryRoots().contains(virtualFile);
  }

  public boolean isLibraryRoot(@Nullable VirtualFile virtualFile, GraphQLLibraryAttachmentScope... attachmentScopes) {
    return virtualFile != null && getLibraryRoots(attachmentScopes).contains(virtualFile);
  }

  public GlobalSearchScope createGlobalScope(Project project) {
    return createScope(project, GraphQLLibraryAttachmentScope.GLOBAL);
  }

  public GlobalSearchScope createScope(Project project, GraphQLLibraryAttachmentScope... attachmentScopes) {
    return GlobalSearchScope.filesWithLibrariesScope(project, getLibraryRoots(attachmentScopes));
  }

  private void attachLibrary(GraphQLLibrary library) {
    if (LOG.isDebugEnabled()) {
      LOG.debug("Attaching GraphQL library:\n" + library);
    }
    Set<VirtualFile> previousRoots;
    synchronized (attachedLibraries) {
      previousRoots = getAttachedLibraryRoots();
      attachedLibraries.put(library.getDescriptor().getIdentifier(), library);
    }
    librariesChanged(previousRoots);
  }

  private void detachLibrary(GraphQLLibrary library) {
    if (LOG.isDebugEnabled()) {
      LOG.debug("Detaching GraphQL library:\n" + library);
    }
    Set<VirtualFile> previousRoots;
    synchronized (attachedLibraries) {
      previousRoots = getAttachedLibraryRoots();
      if (attachedLibraries.remove(library.getDescriptor().getIdentifier()) == null) {
        return;
      }
    }
    librariesChanged(previousRoots);
  }

  private void librariesChanged(Set<VirtualFile> previousRoots) {
    if (project.isDisposed()) {
      return;
    }

    FileBasedIndex fileBasedIndex = FileBasedIndex.getInstance();
    for (VirtualFile root : getAttachedLibraryRoots()) {
      if (!previousRoots.contains(root)) {
        fileBasedIndex.requestReindex(root);
      }
    }

    GraphQLScopeDependency.getInstance(project).update();
    DaemonCodeAnalyzer.getInstance(project).restart("GraphQLLibraryManager");
  }

  private @Nullable GraphQLLibrary getOrCreateLibrary(GraphQLLibraryDescriptor libraryDescriptor) {
    GraphQLLibrary existingLibrary = bundledLibraries.get(libraryDescriptor);
    if (existingLibrary != null) {
      return existingLibrary;
    }

    VirtualFile file = getBundledLibraryFiles().get(libraryDescriptor);
    if (file == null) {
      return null;
    }

    GraphQLLibrary library = new GraphQLLibrary(libraryDescriptor, Set.of(file.getUrl()));
    bundledLibraries.put(libraryDescriptor, library);
    return library;
  }

  /**
   * The bundled definition files, resolved once per application. They are indexed through
   * {@link GraphQLLibraryIndexContributor#getAdditionalRootsToIndex()}, which the platform reads before any project is scanned.
   */
  public static Map<GraphQLLibraryDescriptor, VirtualFile> getBundledLibraryFiles() {
    Map<GraphQLLibraryDescriptor, VirtualFile> files = ourBundledLibraryFiles;
    if (files != null && files.values().stream().allMatch(VirtualFile::isValid)) {
      return files;
    }
    Map<GraphQLLibraryDescriptor, VirtualFile> resolved = new LinkedHashMap<>();
    for (GraphQLLibraryDescriptor descriptor : BUNDLED_RESOURCE_PATHS.keySet()) {
      VirtualFile file = runAndLogException(() -> resolveBundledLibraryDefinition(descriptor));
      if (file == null) {
        file = runAndLogException(() -> tryRefreshAndReload(descriptor));
      }
      if (file != null) {
        resolved.put(descriptor, file);
      }
    }
    files = Collections.unmodifiableMap(resolved);
    if (files.size() == BUNDLED_RESOURCE_PATHS.size()) {
      ourBundledLibraryFiles = files;
    }
    return files;
  }

  private static @Nullable VirtualFile tryRefreshAndReload(GraphQLLibraryDescriptor libraryDescriptor) {
    URL definitionsDirUrl = GraphQLLibraryManager.class.getClassLoader().getResource(DEFINITIONS_RESOURCE_DIR);
    if (definitionsDirUrl == null) return null;
    Couple<String> urlParts = URLUtil.splitJarUrl(definitionsDirUrl.getFile());
    if (urlParts == null) return null;
    String jarPath = PathUtil.toSystemIndependentName(urlParts.getFirst());
    if (jarPath == null) return null;
    if (StandardFileSystems.local().refreshAndFindFileByPath(jarPath) == null) return null;
    VirtualFile jarFile = StandardFileSystems.zip().refreshAndFindFileByPath(jarPath + URLUtil.JAR_SEPARATOR);
    if (jarFile == null) return null;
    VirtualFile definitionsDir = refreshAndFindChild(jarFile, DEFINITIONS_RESOURCE_DIR);
    if (definitionsDir == null || !definitionsDir.isDirectory() || !definitionsDir.isValid()) return null;

    return resolveBundledLibraryDefinition(libraryDescriptor);
  }

  private static @Nullable VirtualFile resolveBundledLibraryDefinition(GraphQLLibraryDescriptor descriptor) {
    String resourceName = BUNDLED_RESOURCE_PATHS.get(descriptor);
    if (resourceName == null) {
      LOG.error("No resource files found for library: " + descriptor);
      return null;
    }
    URL resource = GraphQLLibraryManager.class.getClassLoader().getResource(DEFINITIONS_RESOURCE_DIR + "/" + resourceName);
    if (resource == null) {
      LOG.error("Resource not found: " + resourceName);
      return null;
    }
    VirtualFile file = VirtualFileManager.getInstance().findFileByUrl(convertFromUrl(resource));
    return file != null && file.isValid() ? file : null;
  }

  private static String convertFromUrl(URL url) {
    String vfsUrl = VirtualFileUtil.convertFromUrl(url);
    if (vfsUrl.startsWith(StandardFileSystems.JAR_PROTOCOL_PREFIX)) {
      return StandardFileSystems.ZIP_PROTOCOL_PREFIX + vfsUrl.substring(StandardFileSystems.JAR_PROTOCOL_PREFIX.length());
    }
    return vfsUrl;
  }

  private static @Nullable VirtualFile refreshAndFindChild(VirtualFile directory, String name) {
    VirtualFile child = directory.findChild(name);
    if (child == null && directory instanceof NewVirtualFile newVirtualFile) {
      child = newVirtualFile.refreshAndFindChild(name);
    }
    return child;
  }

  private static @Nullable VirtualFile runAndLogException(Supplier<@Nullable VirtualFile> block) {
    try {
      return block.get();
    }
    catch (ProcessCanceledException | CancellationException e) {
      throw e;
    }
    catch (Throwable e) {
      LOG.error(e);
      return null;
    }
  }
}
