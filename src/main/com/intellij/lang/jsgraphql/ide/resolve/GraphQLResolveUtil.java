package com.intellij.lang.jsgraphql.ide.resolve;

import com.intellij.lang.jsgraphql.psi.GraphQLDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLEnumValue;
import com.intellij.lang.jsgraphql.psi.GraphQLFile;
import com.intellij.lang.jsgraphql.psi.GraphQLIdentifier;
import com.intellij.lang.jsgraphql.psi.GraphQLNamedElement;
import com.intellij.lang.jsgraphql.psi.GraphQLReferenceElement;
import com.intellij.lang.jsgraphql.psi.GraphQLTypeNameDefinition;
import com.intellij.lang.jsgraphql.schema.library.GraphQLLibrary;
import com.intellij.lang.jsgraphql.schema.library.GraphQLLibraryDescriptor;
import com.intellij.lang.jsgraphql.schema.library.GraphQLLibraryManager;
import consulo.application.util.function.CommonProcessors;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFile;
import consulo.language.psi.PsiManager;
import consulo.language.psi.PsiReference;
import consulo.language.psi.util.PsiTreeUtil;
import consulo.logging.Logger;
import consulo.module.content.ProjectRootManager;
import consulo.project.Project;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;

public final class GraphQLResolveUtil {

  private static final Logger LOG = Logger.getInstance(GraphQLResolveUtil.class);

  private GraphQLResolveUtil() {
  }

  public static void processFilesInLibrary(GraphQLLibraryDescriptor libraryDescriptor,
                                           PsiElement context,
                                           Predicate<? super GraphQLFile> processor) {
    GraphQLLibrary library = GraphQLLibraryManager.getInstance(context.getProject()).findLibrary(libraryDescriptor);
    if (library == null) {
      LOG.warn("Library is not found: " + libraryDescriptor);
      return;
    }

    PsiManager psiManager = context.getManager();
    for (VirtualFile root : library.getSourceRoots()) {
      PsiFile file = psiManager.findFile(root);
      if (!(file instanceof GraphQLFile) || !file.isValid()) {
        LOG.warn("Library file is invalid: " + root.getPath());
        continue;
      }

      if (!processor.test(((GraphQLFile)file))) return;
    }
  }

  public static Collection<GraphQLFile> getLibraryFiles(GraphQLLibraryDescriptor libraryDescriptor,
                                                                 PsiElement context) {
    CommonProcessors.CollectUniquesProcessor<GraphQLFile> processor = new CommonProcessors.CollectUniquesProcessor<>();
    processFilesInLibrary(libraryDescriptor, context, processor);
    return processor.getResults();
  }

  public static @Nullable GraphQLDefinition findContainingDefinition(@Nullable PsiElement element) {
    return PsiTreeUtil.getParentOfType(element, GraphQLDefinition.class, false);
  }

  /**
   * This method is only a temporary workaround for current PSI implementation for symbol declarations.
   * By platform guidelines a symbol which defines a new name should implement PsiNamedElement interface.
   * But now when we resolve a reference most of the time we get a GraphQLIdentifier as a result,
   * but the real declaration we need is a node somewhere up in the PSI tree
   * like GraphQLObjectTypeDefinition, GraphQLFieldDefinition, etc.
   */
  public static @Nullable PsiElement adjustResolvedDefinition(@Nullable PsiElement resolveTarget) {
    if (resolveTarget == null) return null;

    PsiElement definition = resolveTarget instanceof GraphQLIdentifier ? resolveTarget.getParent() : resolveTarget;
    if (definition instanceof GraphQLEnumValue) {
      definition = definition.getParent();
    }
    if (definition instanceof GraphQLTypeNameDefinition) {
      definition = definition.getParent();
    }
    return definition;
  }

  public static @Nullable PsiElement resolve(@Nullable PsiElement element) {
    if (element instanceof GraphQLReferenceElement referenceElement) {
      PsiReference reference = referenceElement.getReference();
      return reference != null ? adjustResolvedDefinition(reference.resolve()) : null;
    }

    if (element instanceof GraphQLNamedElement namedElement) {
      final PsiElement nameIdentifier = namedElement.getNameIdentifier();
      if (nameIdentifier != null) {
        PsiReference reference = nameIdentifier.getReference();
        if (reference != null) {
          return adjustResolvedDefinition(reference.resolve());
        }
      }
      return null;
    }

    return null;
  }

  public static void processDirectoriesUpToContentRoot(Project project,
                                                       VirtualFile fileOrDir,
                                                       Predicate<? super VirtualFile> directoryProcessor) {
    if (project.isDisposed()) {
      return;
    }
    VirtualFile dir = fileOrDir.isDirectory() ? fileOrDir : fileOrDir.getParent();
    if (dir == null) {
      return;
    }
    VirtualFile stopAt = getBaseDirectoryFor(project, dir);
    while (dir != null && stopAt != null) {
      if (!directoryProcessor.test(dir)) {
        return;
      }
      if (dir.equals(stopAt)) {
        return;
      }
      else {
        dir = dir.getParent();
      }
    }
  }

  private static @Nullable VirtualFile getBaseDirectoryFor(Project project, VirtualFile file) {
    Set<VirtualFile> contentRoots = new HashSet<>(Arrays.asList(ProjectRootManager.getInstance(project).getContentRoots()));
    VirtualFile baseDirectory = null;
    for (VirtualFile current = file; current != null; current = current.getParent()) {
      if (contentRoots.contains(current)) {
        baseDirectory = current;
      }
    }
    return baseDirectory;
  }
}
