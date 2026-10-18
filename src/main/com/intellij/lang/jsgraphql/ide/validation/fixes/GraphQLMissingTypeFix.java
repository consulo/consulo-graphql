/*
 * Copyright (c) 2019-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.validation.fixes;

import consulo.language.editor.inspection.LocalQuickFixAndIntentionActionOnPsiElement;
import com.intellij.lang.jsgraphql.GraphQLLanguage;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import com.intellij.lang.jsgraphql.psi.GraphQLDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLIdentifier;
import com.intellij.lang.jsgraphql.psi.GraphQLInputValueDefinition;
import consulo.document.Document;
import consulo.codeEditor.Editor;
import consulo.codeEditor.util.EditorModificationUtil;
import consulo.localize.LocalizeValue;
import consulo.project.Project;
import consulo.util.lang.StringUtil;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFile;
import consulo.language.psi.PsiFileFactory;
import consulo.language.psi.PsiWhiteSpace;
import consulo.language.codeStyle.CodeStyleManager;
import consulo.language.editor.util.PsiEditorUtil;
import consulo.language.psi.util.PsiTreeUtil;
import org.jspecify.annotations.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Fix to create a new type definition while authoring schemas as SDL.
 */
public class GraphQLMissingTypeFix extends LocalQuickFixAndIntentionActionOnPsiElement {

  private final GraphQLTypeKind typeKind;
  private final String typeName;

  enum GraphQLTypeKind {
    TYPE,
    INTERFACE,
    UNION,
    SCALAR,
    ENUM,
    INPUT
  }

  private GraphQLMissingTypeFix(GraphQLIdentifier element, GraphQLTypeKind typeKind) {
    super(element);
    typeName = element.getText();
    this.typeKind = typeKind;
  }

  @Override
  public LocalizeValue getText() {
    return GraphQLLocalize.graphqlIntentionNameAddMissingType(StringUtil.toLowerCase(typeKind.name()), this.typeName);
  }

  @Override
  public void invoke(Project project,
                     PsiFile psiFile,
                     @Nullable Editor editor,
                     PsiElement startElement,
                     PsiElement endElement) {
    if (editor == null) {
      editor = PsiEditorUtil.findEditor(startElement);
      if (editor == null) {
        return;
      }
    }
    final GraphQLDefinition definition = PsiTreeUtil.getParentOfType(startElement, GraphQLDefinition.class);
    if (definition == null) {
      return;
    }
    editor.getCaretModel().moveToOffset(definition.getTextRange().getEndOffset() + 1);
    String code = StringUtil.toLowerCase(typeKind.name()) + " " + typeName;
    String caret = "__caret__";
    switch (typeKind) {
      case ENUM, TYPE, INTERFACE, INPUT -> code += " {\n" + caret + "\n}";
      case SCALAR -> code += caret;
      case UNION -> code += " = " + caret;
    }
    final PsiFile codeFile = PsiFileFactory.getInstance(project).createFileFromText("", GraphQLLanguage.INSTANCE, code);
    CodeStyleManager.getInstance(project).reformat(codeFile);
    assert codeFile.getViewProvider().getDocument() != null;
    CodeStyleManager.getInstance(project).reformat(codeFile);
    final Document document = codeFile.getViewProvider().getDocument();
    if (document != null) {
      code = document.getText();
    }
    int caretDelta = 0;
    if (code.contains(caret)) {
      caretDelta = code.indexOf(caret) + 1;
      code = code.replace(caret, "");
    }

    final String lineBefore = definition.getNextSibling() instanceof PsiWhiteSpace ? "" : "\n";

    EditorModificationUtil.insertStringAtCaret(editor, lineBefore + "\n" + code + "\n", false, caretDelta);
  }

  public static List<GraphQLMissingTypeFix> getApplicableFixes(GraphQLIdentifier typeName) {
    final List<GraphQLMissingTypeFix> fixes = new ArrayList<>();
    final GraphQLInputValueDefinition inputValueDefinition = PsiTreeUtil.getParentOfType(typeName, GraphQLInputValueDefinition.class);
    if (inputValueDefinition != null) {
      // input types: input object, enum, scalar
      fixes.add(new GraphQLMissingTypeFix(typeName, GraphQLTypeKind.INPUT));
      fixes.add(new GraphQLMissingTypeFix(typeName, GraphQLTypeKind.ENUM));
      fixes.add(new GraphQLMissingTypeFix(typeName, GraphQLTypeKind.SCALAR));
    }
    else {
      // output types: typeKind, interface, enum, union, scalar
      fixes.add(new GraphQLMissingTypeFix(typeName, GraphQLTypeKind.TYPE));
      fixes.add(new GraphQLMissingTypeFix(typeName, GraphQLTypeKind.INTERFACE));
      fixes.add(new GraphQLMissingTypeFix(typeName, GraphQLTypeKind.ENUM));
      fixes.add(new GraphQLMissingTypeFix(typeName, GraphQLTypeKind.SCALAR));
      fixes.add(new GraphQLMissingTypeFix(typeName, GraphQLTypeKind.UNION));
    }
    return fixes;
  }
}
