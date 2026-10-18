/*
 *  Copyright (c) 2015-present, Jim Kynde Meyer
 *  All rights reserved.
 *
 *  This source code is licensed under the MIT license found in the
 *  LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.findUsages;

import com.intellij.lang.jsgraphql.psi.GraphQLReferenceElement;
import consulo.annotation.component.ExtensionImpl;
import consulo.language.psi.PsiElement;
import consulo.usage.UsageType;
import consulo.usage.UsageTypeProvider;
import org.jspecify.annotations.Nullable;

/**
 * Shows field access as "read" in the find usages panel
 */
@ExtensionImpl
public final class GraphQLUsageTypeProvider implements UsageTypeProvider {
  @Override
  public @Nullable UsageType getUsageType(PsiElement element) {
    return element instanceof GraphQLReferenceElement ? UsageType.READ : null;
  }
}
