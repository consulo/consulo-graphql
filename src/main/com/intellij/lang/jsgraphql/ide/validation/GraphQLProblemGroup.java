package com.intellij.lang.jsgraphql.ide.validation;

import consulo.language.editor.annotation.ProblemGroup;
import org.jspecify.annotations.Nullable;

public class GraphQLProblemGroup implements ProblemGroup {
  private final String myName;

  public GraphQLProblemGroup(String name) {
    myName = name;
  }

  @Override
  public @Nullable String getProblemName() {
    return myName;
  }
}
