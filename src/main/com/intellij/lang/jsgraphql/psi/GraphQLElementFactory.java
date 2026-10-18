package com.intellij.lang.jsgraphql.psi;

import com.intellij.lang.jsgraphql.GraphQLFileType;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFileFactory;
import consulo.language.psi.PsiParserFacade;
import consulo.project.Project;

public final class GraphQLElementFactory {
  public static GraphQLFile createFile(Project project, String text) {
    return createFile(project, "dummy", text);
  }

  public static GraphQLFile createFile(Project project, String fileName, String text) {
    String filename = String.format("%s.%s", fileName, GraphQLFileType.INSTANCE.getDefaultExtension());
    return (GraphQLFile)PsiFileFactory.getInstance(project)
      .createFileFromText(filename, GraphQLFileType.INSTANCE, text);
  }

  public static PsiElement createWhiteSpace(Project project) {
    return createWhiteSpace(project, " ");
  }

  public static PsiElement createNewLine(Project project) {
    return createWhiteSpace(project, "\n");
  }

  public static PsiElement createWhiteSpace(Project project, String text) {
    return PsiParserFacade.getInstance(project).createWhiteSpaceFromText(text);
  }
}
