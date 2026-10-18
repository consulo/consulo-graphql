package com.intellij.lang.jsgraphql.ide.editor;

import com.intellij.lang.jsgraphql.psi.GraphQLArguments;
import com.intellij.lang.jsgraphql.psi.GraphQLFile;
import com.intellij.lang.jsgraphql.psi.GraphQLObjectValue;
import consulo.annotation.component.ExtensionImpl;
import consulo.codeEditor.Editor;
import consulo.language.editor.AutoPopupController;
import consulo.language.editor.action.TypedHandlerDelegate;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFile;
import consulo.project.Project;

@ExtensionImpl
public final class GraphQLTypedHandlerDelegate extends TypedHandlerDelegate {
  @Override
  public Result checkAutoPopup(char charTyped, Project project, Editor editor, PsiFile file) {
    if (!(file instanceof GraphQLFile)) {
      return super.checkAutoPopup(charTyped, project, editor, file);
    }

    AutoPopupController autoPopupController = AutoPopupController.getInstance(project);
    if (charTyped == '@' || charTyped == '$' || charTyped == '[' || charTyped == '(') {
      autoPopupController.scheduleAutoPopup(editor);
      return Result.STOP;
    }

    if (charTyped == '{') {
      PsiElement element = file.findElementAt(editor.getCaretModel().getOffset());
      PsiElement parent = element != null ? element.getParent() : null;
      if (parent instanceof GraphQLArguments || parent instanceof GraphQLObjectValue) {
        autoPopupController.scheduleAutoPopup(editor);
        return Result.STOP;
      }
    }

    return super.checkAutoPopup(charTyped, project, editor, file);
  }
}
