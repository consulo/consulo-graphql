/*
 *  Copyright (c) 2015-present, Jim Kynde Meyer
 *  All rights reserved.
 *
 *  This source code is licensed under the MIT license found in the
 *  LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.documentation;

import consulo.localize.LocalizeValue;
import consulo.navigation.ItemPresentation;
import consulo.language.psi.PsiElement;
import consulo.language.impl.psi.FakePsiElement;
import consulo.ui.image.Image;
import org.jspecify.annotations.Nullable;

final class GraphQLDocumentationPsiElement extends FakePsiElement {
  private final @Nullable PsiElement context;
  private final String type;
  private @Nullable JSGraphQLDocItemPresentation itemPresentation;

  GraphQLDocumentationPsiElement(@Nullable PsiElement context, String link) {
    this.context = context;
    int index = link.lastIndexOf('/');
    this.type = index == -1 ? link : link.substring(index + 1);
  }

  public String getType() {
    return type;
  }

  @Override
  public ItemPresentation getPresentation() {
    if (itemPresentation == null) {
      itemPresentation = new JSGraphQLDocItemPresentation();
    }
    return itemPresentation;
  }

  @Override
  public @Nullable PsiElement getParent() {
    return context;
  }

  private class JSGraphQLDocItemPresentation implements ItemPresentation {
    @Override
    public LocalizeValue getPresentableText() {
      return LocalizeValue.of(type);
    }

    @Override
    public @Nullable String getLocationString() {
      return null;
    }

    @Override
    public @Nullable Image getIcon() {
      return null;
    }
  }
}
