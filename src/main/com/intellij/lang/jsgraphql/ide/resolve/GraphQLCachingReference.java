/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.resolve;

import com.intellij.lang.jsgraphql.psi.impl.GraphQLReferenceMixin;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiReference;
import consulo.language.psi.PsiReferenceBase;
import consulo.language.psi.resolve.ResolveCache;
import consulo.util.collection.ArrayUtil;
import org.jspecify.annotations.Nullable;
import java.util.function.Function;


/**
 * Adds a layer of GraphQL Reference Caching based on ResolveCache
 */
public class GraphQLCachingReference extends PsiReferenceBase<GraphQLReferenceMixin> {

  private final Function<GraphQLReferenceMixin, PsiElement> innerResolver;

  public GraphQLCachingReference(GraphQLReferenceMixin element, Function<GraphQLReferenceMixin, PsiElement> innerResolver) {
    super(element);
    this.innerResolver = innerResolver;
  }

  @Override
  public @Nullable PsiElement resolve() {
    return ResolveCache.getInstance(getElement().getProject())
      .resolveWithCaching(this, GraphQLCachingReference.MyResolver.INSTANCE, false, false);
  }

  private @Nullable PsiElement resolveInner() {
    return innerResolver.apply(myElement);
  }

  @Override
  public Object[] getVariants() {
    return ArrayUtil.EMPTY_OBJECT_ARRAY;
  }

  private static class MyResolver implements ResolveCache.Resolver {
    private static final GraphQLCachingReference.MyResolver INSTANCE = new GraphQLCachingReference.MyResolver();

    @Override
    public @Nullable PsiElement resolve(PsiReference ref, boolean incompleteCode) {
      return ((GraphQLCachingReference)ref).resolveInner();
    }
  }
}
