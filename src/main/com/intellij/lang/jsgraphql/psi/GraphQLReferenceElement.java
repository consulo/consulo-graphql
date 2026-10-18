package com.intellij.lang.jsgraphql.psi;

import org.jspecify.annotations.Nullable;

public interface GraphQLReferenceElement extends GraphQLElement {

  @Nullable
  String getReferenceName();
}
