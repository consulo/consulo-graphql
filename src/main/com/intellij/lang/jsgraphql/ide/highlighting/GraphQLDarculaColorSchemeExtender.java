package com.intellij.lang.jsgraphql.ide.highlighting;

import consulo.annotation.component.ExtensionImpl;
import consulo.colorScheme.AttributesFlyweightBuilder;
import consulo.colorScheme.EditorColorSchemeExtender;
import consulo.colorScheme.EditorColorsScheme;
import consulo.ui.color.RGBColor;

@ExtensionImpl
public final class GraphQLDarculaColorSchemeExtender implements EditorColorSchemeExtender {
  @Override
  public void extend(Builder builder) {
    builder.add(GraphQLSyntaxAnnotator.UNUSED_FRAGMENT, AttributesFlyweightBuilder.create()
      .withForeground(new RGBColor(0x55, 0x55, 0x55))
      .build());

    builder.add(GraphQLSyntaxHighlighter.BANG, AttributesFlyweightBuilder.create()
      .withForeground(new RGBColor(0xCC, 0x78, 0x32))
      .build());
  }

  @Override
  public String getColorSchemeId() {
    return EditorColorsScheme.DARCULA_SCHEME_NAME;
  }
}
