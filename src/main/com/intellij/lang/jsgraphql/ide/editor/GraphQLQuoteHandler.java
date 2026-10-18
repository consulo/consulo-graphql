/*
 *  Copyright (c) 2015-present, Jim Kynde Meyer
 *  All rights reserved.
 *
 *  This source code is licensed under the MIT license found in the
 *  LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.editor;

import com.intellij.lang.jsgraphql.GraphQLLanguage;
import com.intellij.lang.jsgraphql.psi.GraphQLElementTypes;
import com.intellij.lang.jsgraphql.psi.GraphQLExtendedElementTypes;
import consulo.annotation.component.ExtensionImpl;
import consulo.codeEditor.HighlighterIterator;
import consulo.language.Language;
import consulo.language.editor.action.LanguageQuoteHandler;
import consulo.language.editor.action.SimpleTokenSetQuoteHandler;

@ExtensionImpl
public final class GraphQLQuoteHandler extends SimpleTokenSetQuoteHandler implements LanguageQuoteHandler {

  public GraphQLQuoteHandler() {
    super(GraphQLExtendedElementTypes.SINGLE_QUOTES);
  }

  @Override
  public boolean isOpeningQuote(final HighlighterIterator iterator, final int offset) {
    return iterator.getTokenType() == GraphQLElementTypes.OPEN_QUOTE;
  }

  @Override
  public boolean isClosingQuote(final HighlighterIterator iterator, final int offset) {
    return iterator.getTokenType() == GraphQLElementTypes.CLOSING_QUOTE;
  }

  @Override
  public Language getLanguage() {
    return GraphQLLanguage.INSTANCE;
  }
}
