package com.intellij.lang.jsgraphql.ide.validation.inspections;

import com.intellij.lang.jsgraphql.GraphQLLanguage;
import com.intellij.lang.jsgraphql.GraphQLUtil;
import com.intellij.lang.jsgraphql.ide.resolve.GraphQLResolveUtil;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import com.intellij.lang.jsgraphql.psi.GraphQLArgument;
import com.intellij.lang.jsgraphql.psi.GraphQLArguments;
import com.intellij.lang.jsgraphql.psi.GraphQLDirective;
import com.intellij.lang.jsgraphql.psi.GraphQLDirectivesAware;
import com.intellij.lang.jsgraphql.psi.GraphQLEnumValue;
import com.intellij.lang.jsgraphql.psi.GraphQLField;
import com.intellij.lang.jsgraphql.psi.GraphQLIdentifier;
import com.intellij.lang.jsgraphql.psi.GraphQLNamedElement;
import com.intellij.lang.jsgraphql.psi.GraphQLObjectField;
import com.intellij.lang.jsgraphql.psi.GraphQLStringValue;
import com.intellij.lang.jsgraphql.psi.GraphQLVisitor;
import com.intellij.lang.jsgraphql.schema.GraphQLKnownTypes;
import consulo.annotation.component.ExtensionImpl;
import consulo.language.Language;
import consulo.language.editor.inspection.LocalInspectionTool;
import consulo.language.editor.inspection.ProblemHighlightType;
import consulo.language.editor.inspection.ProblemsHolder;
import consulo.language.editor.rawHighlight.HighlightDisplayLevel;
import consulo.language.psi.PsiElementVisitor;
import consulo.localize.LocalizeValue;
import consulo.util.lang.StringUtil;
import org.jspecify.annotations.Nullable;

import java.util.Objects;

@ExtensionImpl
public final class GraphQLDeprecatedSymbolsInspection extends LocalInspectionTool {
  @Override
  public PsiElementVisitor buildVisitor(ProblemsHolder holder, boolean isOnTheFly) {
    return new GraphQLVisitor() {
      @Override
      public void visitField(GraphQLField field) {
        super.visitField(field);
        checkForDeprecation(field);
      }

      @Override
      public void visitArgument(GraphQLArgument argument) {
        super.visitArgument(argument);
        checkForDeprecation(argument);
      }

      @Override
      public void visitObjectField(GraphQLObjectField objectField) {
        super.visitObjectField(objectField);
        checkForDeprecation(objectField);
      }

      @Override
      public void visitEnumValue(GraphQLEnumValue enumValue) {
        super.visitEnumValue(enumValue);
        checkForDeprecation(enumValue);
      }

      private void checkForDeprecation(GraphQLNamedElement namedElement) {
        GraphQLIdentifier identifier = namedElement.getNameIdentifier();
        if (identifier == null) return;
        GraphQLDirectivesAware directivesAware = GraphQLUtil.asSafely(GraphQLResolveUtil.resolve(namedElement), GraphQLDirectivesAware.class);
        if (directivesAware == null) return;
        GraphQLDirective directive = null;
        for (GraphQLDirective candidate : directivesAware.getDirectives()) {
          if (Objects.equals(candidate.getName(), GraphQLKnownTypes.DIRECTIVE_DEPRECATED)) {
            directive = candidate;
            break;
          }
        }
        if (directive == null) return;

        String deprecationReason = null;
        GraphQLArguments arguments = directive.getArguments();
        if (arguments != null) {
          for (GraphQLArgument argument : arguments.getArgumentList()) {
            if (Objects.equals(argument.getName(), GraphQLKnownTypes.DIRECTIVE_DEPRECATED_REASON)) {
              GraphQLStringValue stringValue = GraphQLUtil.asSafely(argument.getValue(), GraphQLStringValue.class);
              deprecationReason = stringValue != null ? stringValue.getValueAsString() : null;
              break;
            }
          }
        }

        LocalizeValue description = !StringUtil.isEmptyOrSpaces(deprecationReason)
                                    ? GraphQLLocalize.graphqlInspectionDeprecatedSymbolsDescriptionTemplate(deprecationReason)
                                    : GraphQLLocalize.graphqlInspectionDeprecatedSymbolsDescriptionTemplateDefault();

        holder.newProblem(description)
          .range(identifier)
          .highlightType(ProblemHighlightType.LIKE_DEPRECATED)
          .create();
      }
    };
  }

  @Override
  public String getShortName() {
    return "GraphQLDeprecatedSymbols";
  }

  @Override
  public LocalizeValue getDisplayName() {
    return GraphQLLocalize.graphqlInspectionDisplayNameDeprecatedSymbols();
  }

  @Override
  public LocalizeValue getGroupDisplayName() {
    return GraphQLLocalize.graphqlInspectionGroupGeneral();
  }

  @Override
  public HighlightDisplayLevel getDefaultLevel() {
    return HighlightDisplayLevel.WEAK_WARNING;
  }

  @Override
  public boolean isEnabledByDefault() {
    return true;
  }

  @Override
  public @Nullable Language getLanguage() {
    return GraphQLLanguage.INSTANCE;
  }
}
