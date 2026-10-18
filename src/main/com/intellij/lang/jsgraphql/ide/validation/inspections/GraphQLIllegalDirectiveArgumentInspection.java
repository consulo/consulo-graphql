package com.intellij.lang.jsgraphql.ide.validation.inspections;

import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import consulo.annotation.component.ExtensionImpl;
import consulo.language.editor.inspection.UnfairLocalInspectionTool;
import consulo.language.editor.rawHighlight.HighlightDisplayLevel;
import consulo.localize.LocalizeValue;

@ExtensionImpl
public final class GraphQLIllegalDirectiveArgumentInspection extends GraphQLInspection implements UnfairLocalInspectionTool {
  @Override
  public String getShortName() {
    return "GraphQLIllegalDirectiveArgument";
  }

  @Override
  public LocalizeValue getDisplayName() {
    return GraphQLLocalize.graphqlInspectionDisplayNameIllegalDirectiveArgument();
  }

  @Override
  public LocalizeValue getGroupDisplayName() {
    return GraphQLLocalize.graphqlInspectionGroupSchema();
  }

  @Override
  public HighlightDisplayLevel getDefaultLevel() {
    return HighlightDisplayLevel.ERROR;
  }

  @Override
  public boolean isEnabledByDefault() {
    return true;
  }
}
