package com.intellij.lang.jsgraphql.ide.validation.inspections;

import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import consulo.annotation.component.ExtensionImpl;
import consulo.language.editor.inspection.UnfairLocalInspectionTool;
import consulo.language.editor.rawHighlight.HighlightDisplayLevel;
import consulo.localize.LocalizeValue;

@ExtensionImpl
public final class GraphQLUnresolvedReferenceInspection extends GraphQLInspection implements UnfairLocalInspectionTool {
  public static final String SHORT_NAME = GraphQLInspection.getInspectionShortName(GraphQLUnresolvedReferenceInspection.class);

  @Override
  public String getShortName() {
    return "GraphQLUnresolvedReference";
  }

  @Override
  public LocalizeValue getDisplayName() {
    return GraphQLLocalize.graphqlInspectionDisplayNameUnresolvedReference();
  }

  @Override
  public LocalizeValue getGroupDisplayName() {
    return GraphQLLocalize.graphqlInspectionGroupGeneral();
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
