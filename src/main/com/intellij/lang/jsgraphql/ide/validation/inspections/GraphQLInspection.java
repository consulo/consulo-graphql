package com.intellij.lang.jsgraphql.ide.validation.inspections;

import consulo.language.Language;
import consulo.language.editor.rawHighlight.HighlightDisplayLevel;
import consulo.language.editor.rawHighlight.HighlightDisplayKey;
import consulo.language.editor.highlight.HighlightingLevelManager;
import consulo.language.editor.intention.EmptyIntentionAction;
import consulo.language.editor.intention.IntentionAction;
import consulo.language.editor.inspection.scheme.InspectionProfile;
import consulo.language.editor.inspection.InspectionSuppressor;
import consulo.language.editor.inspection.LocalInspectionTool;
import consulo.language.editor.inspection.SuppressionUtil;
import consulo.language.editor.inspection.scheme.LocalInspectionToolWrapper;
import consulo.language.editor.annotation.AnnotationBuilder;
import consulo.language.editor.annotation.AnnotationHolder;
import consulo.language.editor.annotation.HighlightSeverity;
import consulo.language.editor.annotation.ProblemGroup;
import consulo.language.inject.InjectedLanguageManager;
import com.intellij.lang.jsgraphql.GraphQLLanguage;
import com.intellij.lang.jsgraphql.ide.validation.GraphQLProblemGroup;
import com.intellij.lang.jsgraphql.schema.library.GraphQLLibraryManager;
import consulo.localize.LocalizeValue;
import consulo.logging.Logger;
import consulo.project.Project;
import consulo.virtualFileSystem.VirtualFile;
import consulo.language.editor.inspection.scheme.InspectionProjectProfileManager;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFile;
import org.jspecify.annotations.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

public abstract class GraphQLInspection extends LocalInspectionTool {
  private static final Logger LOG = Logger.getInstance(GraphQLInspection.class);

  @Override
  public Language getLanguage() {
    return GraphQLLanguage.INSTANCE;
  }

  public static boolean isToolEnabled(Project project,
                                      Class<? extends GraphQLInspection> inspectionClass,
                                      @Nullable PsiElement context) {
    HighlightDisplayKey highlightDisplayKey = getHighlightDisplayKeyByClass(inspectionClass);
    if (highlightDisplayKey == null) {
      return false;
    }
    return isToolEnabled(project, highlightDisplayKey, context);
  }

  private static boolean isToolEnabled(Project project,
                                       HighlightDisplayKey highlightDisplayKey,
                                       @Nullable PsiElement context) {
    InspectionProfile inspectionProfile = InspectionProjectProfileManager.getInstance(project).getCurrentProfile();
    return context != null
           ? inspectionProfile.isToolEnabled(highlightDisplayKey, context)
           : inspectionProfile.isToolEnabled(highlightDisplayKey);
  }

  private static @Nullable HighlightDisplayKey getHighlightDisplayKeyByClass(Class<? extends GraphQLInspection> inspectionClass) {
    String shortName = getShortName(inspectionClass.getSimpleName());
    return HighlightDisplayKey.find(shortName);
  }

  public static String getInspectionShortName(Class<? extends GraphQLInspection> inspectionClass) {
    return getShortName(inspectionClass.getSimpleName());
  }

  private static HighlightSeverity getSeverity(HighlightDisplayKey highlightDisplayKey,
                                                        PsiElement element) {
    return getHighlightDisplayLevel(highlightDisplayKey, element).getSeverity();
  }

  public static HighlightDisplayLevel getHighlightDisplayLevel(Class<? extends GraphQLInspection> inspectionClass,
                                                                        PsiElement element) {
    HighlightDisplayKey highlightDisplayKey = getHighlightDisplayKeyByClass(inspectionClass);
    if (highlightDisplayKey == null) {
      LOG.error("Inspection " + inspectionClass + " is not registered");
      return HighlightDisplayLevel.ERROR;
    }
    return getHighlightDisplayLevel(highlightDisplayKey, element);
  }

  private static HighlightDisplayLevel getHighlightDisplayLevel(HighlightDisplayKey highlightDisplayKey,
                                                                         PsiElement element) {
    InspectionProfile inspectionProfile = InspectionProjectProfileManager.getInstance(element.getProject()).getCurrentProfile();
    return inspectionProfile.getErrorLevel(highlightDisplayKey, element);
  }

  private static @Nullable LocalInspectionToolWrapper getInspectionToolWrapper(PsiElement element,
                                                                               String inspectionId,
                                                                               InspectionProfile inspectionProfile) {
    return (LocalInspectionToolWrapper)inspectionProfile.getInspectionTool(inspectionId, element);
  }

  private static boolean isSuppressedInHostLanguage(Project project,
                                                    PsiFile file,
                                                    String toolId) {
    InjectedLanguageManager injectedLanguageManager = InjectedLanguageManager.getInstance(project);
    boolean isInjected = injectedLanguageManager.isInjectedFragment(file);
    if (!isInjected) return false;

    PsiElement context = file.getContext();
    if (context == null) {
      return false;
    }
    for (InspectionSuppressor inspectionSuppressor : InspectionSuppressor.forLanguage(context.getLanguage())) {
      if (inspectionSuppressor.isSuppressedFor(context, toolId)) {
        return true;
      }
    }
    return false;
  }

  public static void createAnnotation(AnnotationHolder annotationHolder,
                                      PsiElement element,
                                      String message) {
    createAnnotation(annotationHolder, element, message, null, null);
  }

  public static void createAnnotation(AnnotationHolder annotationHolder,
                                      PsiElement element,
                                      String message,
                                      @Nullable Function<AnnotationBuilder, AnnotationBuilder> builderConsumer) {
    createAnnotation(annotationHolder, element, message, null, builderConsumer);
  }

  public static void createAnnotation(AnnotationHolder annotationHolder,
                                      PsiElement element,
                                      String message,
                                      @Nullable Class<? extends GraphQLInspection> inspectionClass,
                                      @Nullable Function<AnnotationBuilder, AnnotationBuilder> annotationBuilderProcessor) {
    AnnotationBuilder annotationBuilder = createAnnotationBuilder(annotationHolder, element, message, inspectionClass);
    if (annotationBuilder == null) {
      return;
    }

    if (annotationBuilderProcessor != null) {
      annotationBuilder = annotationBuilderProcessor.apply(annotationBuilder);
    }
    annotationBuilder.create();
  }

  public static @Nullable AnnotationBuilder createAnnotationBuilder(AnnotationHolder annotationHolder,
                                                                    PsiElement element,
                                                                    String message,
                                                                    @Nullable Class<? extends GraphQLInspection> inspectionClass) {
    HighlightSeverity severity = HighlightSeverity.ERROR;
    List<IntentionAction> fixes = new ArrayList<>();
    ProblemGroup problemGroup = null;

    if (inspectionClass != null) {
      HighlightDisplayKey key = getHighlightDisplayKeyByClass(inspectionClass);
      if (key == null) {
        return null;
      }
      String toolId = key.toString();
      PsiFile file = element.getContainingFile();
      Project project = element.getProject();

      InspectionProfile profile = InspectionProjectProfileManager.getInstance(project).getCurrentProfile();
      LocalInspectionToolWrapper inspectionToolWrapper = getInspectionToolWrapper(element, toolId, profile);
      if (inspectionToolWrapper == null || !isToolEnabled(project, key, file)) {
        return null;
      }

      final LocalInspectionTool tool = inspectionToolWrapper.getTool();
      if (SuppressionUtil.inspectionResultSuppressed(element, tool) || isSuppressedInHostLanguage(project, file, toolId)) {
        return null;
      }

      severity = getSeverity(key, element.getContainingFile());
      problemGroup = new GraphQLProblemGroup(toolId);

      LocalizeValue displayName = inspectionToolWrapper.getDisplayName();
      if (displayName.isNotEmpty()) {
        fixes.add(new EmptyIntentionAction(displayName));
      }
    }

    AnnotationBuilder builder = annotationHolder.newOfSeverity(severity, LocalizeValue.of(message));
    if (problemGroup != null) {
      builder = builder.problemGroup(problemGroup);
    }

    for (IntentionAction fix : fixes) {
      builder = builder.withFix(fix);
    }
    return builder;
  }

  public static boolean isEditorInspectionHighlightingDisabled(Project project, PsiFile file) {
    VirtualFile virtualFile = file.getVirtualFile();
    if (virtualFile != null && GraphQLLibraryManager.getInstance(project).isLibraryRoot(virtualFile)) {
      return true;
    }

    return !HighlightingLevelManager.getInstance(project).shouldInspect(file);
  }
}
