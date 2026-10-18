package com.intellij.lang.jsgraphql.ide.completion;

import consulo.language.editor.AutoPopupController;
import consulo.language.editor.completion.lookup.AddSpaceInsertHandler;
import consulo.language.editor.completion.lookup.InsertHandler;
import consulo.language.editor.completion.lookup.PrioritizedLookupElement;
import consulo.language.editor.completion.lookup.ParenthesesInsertHandler;
import consulo.language.editor.completion.lookup.LookupElement;
import consulo.language.editor.completion.lookup.LookupElementBuilder;
import consulo.language.editor.template.Template;
import consulo.language.editor.template.TemplateManager;
import consulo.document.Document;
import consulo.codeEditor.Editor;
import consulo.project.Project;
import consulo.util.lang.StringUtil;
import consulo.util.lang.CharArrayUtil;
import org.jspecify.annotations.Nullable;

public final class GraphQLCompletionUtil {
  private static final int DEFAULT_SYMBOL_PRIORITY = 5;
  private static final int CONTEXT_SYMBOL_PRIORITY = 30;

  public static final int KEYWORD_PRIORITY = DEFAULT_SYMBOL_PRIORITY;
  public static final int CONTEXT_KEYWORD_PRIORITY = CONTEXT_SYMBOL_PRIORITY;

  public static final int FIELD_PRIORITY = CONTEXT_SYMBOL_PRIORITY + 10; // normal field
  public static final int FIELD_AUX_PRIORITY = FIELD_PRIORITY - 1; // _service from Federation
  public static final int FIELD_SYSTEM_PRIORITY = FIELD_PRIORITY - 2; // __typename

  public static final int IMPLEMENT_FIELD_PRIORITY = FIELD_PRIORITY + 5;

  public static final int TYPE_NAME_PRIORITY = FIELD_PRIORITY;
  public static final int TYPE_NAME_AUX_PRIORITY = TYPE_NAME_PRIORITY - 1; // starts with _
  public static final int TYPE_NAME_SYSTEM_PRIORITY = TYPE_NAME_PRIORITY - 2; // introspection types

  public static final int ARGUMENT_NAME_PRIORITY = FIELD_PRIORITY;

  public static final int VARIABLE_PRIORITY = CONTEXT_SYMBOL_PRIORITY;

  public static final InsertHandler<LookupElement> ARGUMENTS_LIST_HANDLER = (context, item) -> {
    ParenthesesInsertHandler.WITH_PARAMETERS.handleInsert(context, item);
    AutoPopupController.getInstance(context.getProject()).scheduleAutoPopup(context.getEditor());
  };

  /**
   * TODO: This is a temporary hack, should be handled by the formatter which is currently not implemented.
   */
  public static final InsertHandler<LookupElement> ON_KEYWORD_HANDLER = (context, item) -> {
    Document document = context.getDocument();
    CharSequence chars = document.getCharsSequence();
    int offset = context.getEditor().getCaretModel().getOffset();
    int itemStartOffset = offset - item.getLookupString().length();
    int prevCharOffset = itemStartOffset - 1;
    if (prevCharOffset > 0 && !StringUtil.isChar(chars, prevCharOffset, ' ')) {
      document.insertString(itemStartOffset, " ");
    }

    AddSpaceInsertHandler.INSTANCE_WITH_AUTO_POPUP.handleInsert(context, item);
  };

  public static final InsertHandler<LookupElement> ADD_BRACES_HANDLER = (context, item) -> {
    Project project = context.getProject();
    Editor editor = context.getEditor();
    int offset = editor.getCaretModel().getOffset();
    CharSequence chars = editor.getDocument().getCharsSequence();
    int nextChar = CharArrayUtil.shiftForward(chars, offset, " \t\n");

    if (!StringUtil.isChar(chars, nextChar, '{')) {
      Template template = TemplateManager.getInstance(project)
        .createTemplate("graphql_insert_handler_template", "graphql", " {\n$END$\n}");
      template.setToReformat(true);
      TemplateManager.getInstance(project).startTemplate(editor, template);
    }
  };

  private GraphQLCompletionUtil() {
  }

  public static LookupElement createKeywordLookupElement(GraphQLCompletionKeyword keyword) {
    return createKeywordLookupElement(keyword.getText(), KEYWORD_PRIORITY, AddSpaceInsertHandler.INSTANCE_WITH_AUTO_POPUP);
  }

  public static LookupElement createContextKeywordLookupElement(GraphQLCompletionKeyword keyword) {
    return createKeywordLookupElement(keyword.getText(), CONTEXT_KEYWORD_PRIORITY, AddSpaceInsertHandler.INSTANCE_WITH_AUTO_POPUP);
  }

  public static LookupElement createContextKeywordLookupElement(GraphQLCompletionKeyword keyword,
                                                                         @Nullable InsertHandler<LookupElement> insertHandler) {
    return createKeywordLookupElement(keyword.getText(), CONTEXT_KEYWORD_PRIORITY, insertHandler);
  }

  public static LookupElement createOperationNameKeywordLookupElement(GraphQLCompletionKeyword keyword) {
    return createKeywordLookupElement(keyword.getText(), CONTEXT_KEYWORD_PRIORITY, AddColonSpaceInsertHandler.INSTANCE_WITH_AUTO_POPUP);
  }

  private static LookupElement createKeywordLookupElement(String text,
                                                                   int priority,
                                                                   @Nullable InsertHandler<LookupElement> insertHandler) {
    LookupElementBuilder element = LookupElementBuilder.create(text).bold().withInsertHandler(insertHandler);
    return PrioritizedLookupElement.withPriority(element, priority);
  }

  public static LookupElement createVariableLookupElement(String name, @Nullable String typeText) {
    LookupElementBuilder element = LookupElementBuilder.create(name).withTypeText(typeText);
    return PrioritizedLookupElement.withPriority(element, VARIABLE_PRIORITY);
  }

  public static LookupElement createTypeNameLookupElement(String name) {
    return createTypeNameLookupElement(name, null, null);
  }

  public static LookupElement createTypeNameLookupElement(String name,
                                                                   @Nullable String typeText,
                                                                   @Nullable InsertHandler<LookupElement> handler) {
    int priority = TYPE_NAME_PRIORITY;
    if (name.startsWith("__")) {
      priority = TYPE_NAME_SYSTEM_PRIORITY;
    }
    else if (name.startsWith("_")) {
      priority = TYPE_NAME_AUX_PRIORITY;
    }

    LookupElementBuilder element = LookupElementBuilder.create(name)
      .withTypeText(typeText)
      .withInsertHandler(handler);
    return PrioritizedLookupElement.withPriority(element, priority);
  }

  public static LookupElement createDirectiveLocationLookupElement(String name) {
    return PrioritizedLookupElement.withPriority(
      LookupElementBuilder.create(name).bold(),
      TYPE_NAME_PRIORITY
    );
  }

  public static LookupElement createImplementFieldLookupElement(String signature, @Nullable String typeText) {
    return PrioritizedLookupElement.withPriority(
      LookupElementBuilder.create(signature).withTypeText(typeText, true),
      IMPLEMENT_FIELD_PRIORITY
    );
  }

  public static LookupElement createDirectiveNameLookupElement(String name, boolean hasRequiredArgs) {
    LookupElementBuilder element = LookupElementBuilder.create(name);
    if (hasRequiredArgs) {
      // found a required argument so insert the '()' for arguments
      element = element.withInsertHandler(ARGUMENTS_LIST_HANDLER);
    }
    return PrioritizedLookupElement.withPriority(element, TYPE_NAME_PRIORITY);
  }

  public static LookupElement createArgumentNameLookupElement(String name, @Nullable String typeText) {
    return PrioritizedLookupElement.withPriority(
      LookupElementBuilder.create(name)
        .withTypeText(typeText)
        .withInsertHandler(AddColonSpaceInsertHandler.INSTANCE_WITH_AUTO_POPUP),
      ARGUMENT_NAME_PRIORITY
    );
  }

  public static LookupElement createFieldNameLookupElement(String name,
                                                                    @Nullable String typeText,
                                                                    boolean isDeprecated,
                                                                    @Nullable InsertHandler<LookupElement> insertHandler) {
    int priority = FIELD_PRIORITY;
    if (name.startsWith("__")) {
      priority = FIELD_SYSTEM_PRIORITY;
    }
    else if (name.startsWith("_")) {
      priority = FIELD_AUX_PRIORITY;
    }

    LookupElementBuilder element = LookupElementBuilder.create(name)
      .withStrikeoutness(isDeprecated)
      .withTypeText(typeText)
      .withInsertHandler(insertHandler);

    return PrioritizedLookupElement.withPriority(element, priority);
  }

  public static LookupElement createObjectValueFieldNameLookupElement(String name, @Nullable String typeText) {
    LookupElementBuilder element = LookupElementBuilder.create(name)
      .withInsertHandler(AddColonSpaceInsertHandler.INSTANCE_WITH_AUTO_POPUP)
      .withTypeText(typeText);
    return PrioritizedLookupElement.withPriority(element, FIELD_PRIORITY);
  }
}
