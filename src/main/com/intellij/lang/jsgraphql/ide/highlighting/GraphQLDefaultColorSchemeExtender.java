package com.intellij.lang.jsgraphql.ide.highlighting;

import consulo.annotation.component.ExtensionImpl;
import consulo.colorScheme.AttributesFlyweightBuilder;
import consulo.colorScheme.EditorColorSchemeExtender;
import consulo.colorScheme.EditorColorsScheme;
import consulo.ui.color.RGBColor;

@ExtensionImpl
public final class GraphQLDefaultColorSchemeExtender implements EditorColorSchemeExtender {
  @Override
  public void extend(Builder builder) {
    builder.add(GraphQLSyntaxAnnotator.UNUSED_FRAGMENT, AttributesFlyweightBuilder.create()
      .withForeground(new RGBColor(0xD0, 0xD0, 0xD0))
      .build());
  }

  @Override
  public String getColorSchemeId() {
    return EditorColorsScheme.DEFAULT_SCHEME_NAME;
  }
}
