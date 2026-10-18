package com.intellij.lang.jsgraphql.schema;

import com.intellij.lang.jsgraphql.psi.GraphQLElement;
import com.intellij.lang.jsgraphql.types.GraphQLError;
import com.intellij.lang.jsgraphql.types.language.EnumTypeExtensionDefinition;
import com.intellij.lang.jsgraphql.types.language.InputObjectTypeExtensionDefinition;
import com.intellij.lang.jsgraphql.types.language.InterfaceTypeExtensionDefinition;
import com.intellij.lang.jsgraphql.types.language.Node;
import com.intellij.lang.jsgraphql.types.language.ObjectTypeExtensionDefinition;
import com.intellij.lang.jsgraphql.types.language.SDLDefinition;
import com.intellij.lang.jsgraphql.types.language.ScalarTypeExtensionDefinition;
import com.intellij.lang.jsgraphql.types.language.SchemaExtensionDefinition;
import com.intellij.lang.jsgraphql.types.language.SourceLocation;
import com.intellij.lang.jsgraphql.types.language.UnionTypeExtensionDefinition;
import consulo.annotation.access.RequiredReadAction;
import consulo.application.Application;
import consulo.document.Document;
import consulo.language.impl.ast.LeafElement;
import consulo.language.inject.InjectedLanguageManager;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFile;
import consulo.language.psi.PsiManager;
import consulo.language.psi.PsiWhiteSpace;
import consulo.project.Project;
import consulo.util.lang.StringUtil;
import consulo.virtualFileSystem.StandardFileSystems;
import consulo.virtualFileSystem.TempFileSystem;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

import java.util.List;

public final class GraphQLTypeDefinitionUtil {
  private GraphQLTypeDefinitionUtil() {
  }

  public static boolean isExtensionDefinition(@Nullable SDLDefinition<?> definition) {
    return definition instanceof SchemaExtensionDefinition ||
           definition instanceof InputObjectTypeExtensionDefinition ||
           definition instanceof ObjectTypeExtensionDefinition ||
           definition instanceof InterfaceTypeExtensionDefinition ||
           definition instanceof ScalarTypeExtensionDefinition ||
           definition instanceof UnionTypeExtensionDefinition ||
           definition instanceof EnumTypeExtensionDefinition;
  }

  @RequiredReadAction
  public static SourceLocation getSourceLocation(GraphQLElement receiver) {
    InjectedLanguageManager injectedLanguageManager = InjectedLanguageManager.getInstance(receiver.getProject());
    PsiFile file = receiver.getContainingFile();
    boolean isInjected = injectedLanguageManager.isInjectedFragment(file);

    int offset = getLocationOffset(receiver);
    if (isInjected) {
      offset = injectedLanguageManager.injectedToHost(receiver, offset);
      file = injectedLanguageManager.getTopLevelFile(file);
    }

    Document document = file != null ? file.getFileDocument() : null;
    if (document == null || offset < 0 || offset > document.getTextLength()) {
      return SourceLocation.EMPTY;
    }

    int line = document.getLineNumber(offset);
    int col = offset - document.getLineStartOffset(line);

    return new SourceLocation(line, col, file.getViewProvider().getVirtualFile().getPath());
  }

  private static int getLocationOffset(GraphQLElement receiver) {
    return receiver.getNavigationElement().getTextRange().getStartOffset();
  }

  @RequiredReadAction
  public static @Nullable PsiElement findElement(Node<?> receiver, Project project) {
    SourceLocation sourceLocation = receiver.getSourceLocation();
    return sourceLocation != null ? findElement(sourceLocation, project) : null;
  }

  @RequiredReadAction
  public static @Nullable PsiElement findElement(SourceLocation receiver, Project project) {
    if (receiver.getLine() == -1 || receiver.getColumn() == -1 || StringUtil.isEmpty(receiver.getSourceName())) return null;
    VirtualFile virtualFile = findVirtualFile(receiver);
    PsiFile file = virtualFile != null ? PsiManager.getInstance(project).findFile(virtualFile) : null;
    if (file == null) return null;
    Document document = file.getFileDocument();
    int offset = document.getLineStartOffset(receiver.getLine()) + receiver.getColumn();
    PsiElement element = InjectedLanguageManager.getInstance(project).findInjectedElementAt(file, offset);
    if (element == null) {
      element = file.findElementAt(offset);
    }
    if (element == null) {
      return null;
    }

    if (element instanceof PsiWhiteSpace || element instanceof LeafElement) {
      element = element.getParent();
    }

    return element;
  }

  @RequiredReadAction
  public static @Nullable PsiElement findElement(GraphQLError receiver, Project project) {
    Node<?> node = receiver.getNode();
    PsiElement element = node != null ? findElement(node, project) : null;
    if (element != null) {
      return element;
    }
    List<SourceLocation> locations = receiver.getLocations();
    if (locations == null) {
      return null;
    }
    for (SourceLocation location : locations) {
      PsiElement locationElement = findElement(location, project);
      if (locationElement != null) {
        return locationElement;
      }
    }
    return null;
  }

  private static @Nullable VirtualFile findVirtualFile(SourceLocation receiver) {
    VirtualFile file = StandardFileSystems.local().findFileByPath(receiver.getSourceName());
    if (file != null && !file.isValid()) {
      file = null;
    }
    if (file == null && Application.get().isUnitTestMode()) {
      file = TempFileSystem.getInstance().findFileByPath(receiver.getSourceName());
    }
    return file;
  }
}
