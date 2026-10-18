/*
 *  Copyright (c) 2015-present, Jim Kynde Meyer
 *  All rights reserved.
 *
 *  This source code is licensed under the MIT license found in the
 *  LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.psi;

import consulo.language.file.inject.VirtualFileWindow;
import consulo.language.psi.PsiComment;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFile;
import consulo.language.psi.PsiWhiteSpace;
import consulo.language.psi.util.PsiTreeUtil;
import consulo.util.collection.SmartList;
import consulo.virtualFileSystem.VirtualFile;
import consulo.virtualFileSystem.light.LightVirtualFileBase;
import org.jspecify.annotations.Nullable;

import java.util.List;

public final class GraphQLPsiUtil {
  private GraphQLPsiUtil() {
  }

  public static @Nullable PsiElement findContainingTypeNameIdentifier(@Nullable PsiElement psiElement) {
    if (psiElement == null) {
      return null;
    }
    PsiElement typeOwner = PsiTreeUtil.getParentOfType(
      psiElement,
      GraphQLNamedTypeDefinition.class,
      GraphQLNamedTypeExtension.class
    );

    if (typeOwner instanceof GraphQLNamedTypeDefinition typeDefinition) {
      GraphQLTypeNameDefinition typeNameDefinition = typeDefinition.getTypeNameDefinition();
      return typeNameDefinition != null ? typeNameDefinition.getNameIdentifier() : null;
    }
    if (typeOwner instanceof GraphQLNamedTypeExtension typeExtension) {
      GraphQLTypeName typeName = typeExtension.getTypeName();
      return typeName != null ? typeName.getNameIdentifier() : null;
    }
    return null;
  }

  public static @Nullable String findContainingTypeName(@Nullable PsiElement psiElement) {
    PsiElement identifier = findContainingTypeNameIdentifier(psiElement);
    return identifier != null ? identifier.getText() : null;
  }

  public static @Nullable VirtualFile getPhysicalVirtualFile(@Nullable VirtualFile virtualFile) {
    if (virtualFile == null) {
      return null;
    }
    VirtualFile result = virtualFile;
    if (result instanceof LightVirtualFileBase lightFile && lightFile.getOriginalFile() != null) {
      result = lightFile.getOriginalFile();
    }
    if (result instanceof VirtualFileWindow fileWindow) {
      // injected virtual files
      result = fileWindow.getDelegate();
    }
    return result;
  }

  public static @Nullable VirtualFile getPhysicalVirtualFile(@Nullable PsiFile psiFile) {
    return getPhysicalVirtualFile(getOriginalVirtualFile(psiFile));
  }

  private static @Nullable VirtualFile getOriginalVirtualFile(@Nullable PsiFile psiFile) {
    if (psiFile == null || !psiFile.isValid()) {
      return null;
    }
    VirtualFile file = psiFile.getVirtualFile();
    if (file == null) {
      PsiFile originalFile = psiFile.getOriginalFile();
      if (originalFile != psiFile && originalFile.isValid()) {
        file = originalFile.getVirtualFile();
      }
    }
    return file;
  }

  public static String getPhysicalFileName(PsiFile psiFile) {
    VirtualFile virtualFile = getPhysicalVirtualFile(psiFile);
    return virtualFile != null ? virtualFile.getPath() : psiFile.getName();
  }

  public static List<PsiComment> getLeadingFileComments(PsiFile file) {
    List<PsiComment> comments = new SmartList<>();
    PsiElement child = file.getFirstChild();
    if (child instanceof PsiWhiteSpace) {
      child = PsiTreeUtil.skipWhitespacesForward(child);
    }
    while (child instanceof PsiComment comment) {
      comments.add(comment);
      child = PsiTreeUtil.skipWhitespacesForward(child);
    }
    return comments;
  }

  public static PsiElement skipDeclarationDescription(PsiElement element) {
    if (element instanceof GraphQLDescriptionAware descriptionAware) {
      GraphQLDescription description = descriptionAware.getDescription();
      if (description != null) {
        PsiElement target = PsiTreeUtil.skipWhitespacesForward(description);
        if (target != null) {
          return target;
        }
      }
    }
    return element;
  }
}
