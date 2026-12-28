/*
 * Copyright (c) 2019-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.formatter;

import com.intellij.lang.jsgraphql.GraphQLFileType;
import com.intellij.lang.jsgraphql.GraphQLLanguage;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import consulo.annotation.component.ExtensionImpl;
import consulo.language.Language;
import consulo.language.codeStyle.property.CodeStyleDescription;
import consulo.language.codeStyle.property.LanguageCodeStyleProvider;
import consulo.language.codeStyle.property.StandardCodeStylePages;
import consulo.language.codeStyle.property.StandardIndents;

@ExtensionImpl
public final class GraphQLLanguageCodeStyleSettingsProvider implements LanguageCodeStyleProvider {
  @Override
  public Language getLanguage() {
    return GraphQLLanguage.INSTANCE;
  }

  @Override
  public void describe(CodeStyleDescription description) {
    description.indents(StandardIndents.BASIC);
    description.page(StandardCodeStylePages.INDENTS).sample(GraphQLLocalize.codestyleSample(), GraphQLFileType.INSTANCE);
  }
}
