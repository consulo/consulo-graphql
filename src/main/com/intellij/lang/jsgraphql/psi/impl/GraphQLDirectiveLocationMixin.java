/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.psi.impl;

import com.intellij.lang.jsgraphql.ide.resolve.GraphQLResolveUtil;
import com.intellij.lang.jsgraphql.psi.GraphQLDirectiveLocation;
import com.intellij.lang.jsgraphql.psi.GraphQLEnumValue;
import com.intellij.lang.jsgraphql.psi.GraphQLIdentifier;
import com.intellij.lang.jsgraphql.psi.GraphQLRecursiveVisitor;
import com.intellij.lang.jsgraphql.schema.library.GraphQLBundledLibraryTypes;
import consulo.application.util.CachedValueProvider;
import consulo.document.util.TextRange;
import consulo.language.ast.ASTNode;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiModificationTracker;
import consulo.language.psi.PsiReference;
import consulo.language.psi.PsiReferenceBase;
import consulo.language.psi.util.LanguageCachedValueUtil;
import consulo.util.lang.ref.Ref;
import org.jspecify.annotations.Nullable;

import java.util.Objects;

public abstract class GraphQLDirectiveLocationMixin extends GraphQLElementImpl implements GraphQLDirectiveLocation {

  public GraphQLDirectiveLocationMixin(ASTNode node) {
    super(node);
  }

  @Override
  public @Nullable PsiReference getReference() {
    return LanguageCachedValueUtil.getCachedValue(this, () -> {
      final Ref<PsiReference> reference = new Ref<>();
      final GraphQLDirectiveLocationMixin location = this;
      final String locationName = location.getText();

      // TODO: [vepanimas] move to a reference resolver: getReference should only create a reference, not resolve it.
      GraphQLResolveUtil.processFilesInLibrary(GraphQLBundledLibraryTypes.SPECIFICATION, this, file -> {
        file.accept(new GraphQLRecursiveVisitor() {
          @Override
          public void visitEnumValue(GraphQLEnumValue element) {
            if (Objects.equals(element.getName(), locationName)) {
              final GraphQLIdentifier referencedEnumIdentifier = element.getNameIdentifier();
              reference.set(new PsiReferenceBase<>(location, new TextRange(0, location.getTextLength())) {
                @Override
                public PsiElement resolve() {
                  return referencedEnumIdentifier;
                }

                @Override
                public Object [] getVariants() {
                  return PsiReference.EMPTY_ARRAY;
                }
              });
              stopWalking();
              return;
            }
            super.visitEnumValue(element);
          }
        });
        return reference.isNull();
      });

      return CachedValueProvider.Result.create(reference.get(), PsiModificationTracker.MODIFICATION_COUNT);
    });
  }
}
