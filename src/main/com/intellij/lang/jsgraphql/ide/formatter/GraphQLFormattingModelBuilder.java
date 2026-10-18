/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.formatter;

import com.intellij.lang.jsgraphql.GraphQLLanguage;
import consulo.annotation.component.ExtensionImpl;
import consulo.language.Language;
import consulo.language.codeStyle.FormattingContext;
import consulo.language.codeStyle.FormattingModel;
import consulo.language.codeStyle.FormattingModelBuilder;
import consulo.language.codeStyle.FormattingModelProvider;
import consulo.language.codeStyle.Wrap;
import consulo.language.codeStyle.WrapType;

@ExtensionImpl
public final class GraphQLFormattingModelBuilder implements FormattingModelBuilder {
  @Override
  public FormattingModel createModel(FormattingContext formattingContext) {
    return FormattingModelProvider.createFormattingModelForPsiFile(
      formattingContext.getContainingFile(),
      new GraphQLBlock(formattingContext.getNode(), Wrap.createWrap(WrapType.NONE, false), null),
      formattingContext.getCodeStyleSettings());
  }

  @Override
  public Language getLanguage() {
    return GraphQLLanguage.INSTANCE;
  }
}
