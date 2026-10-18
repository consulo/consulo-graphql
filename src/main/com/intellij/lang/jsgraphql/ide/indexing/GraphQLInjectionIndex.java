/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.indexing;

import com.intellij.lang.jsgraphql.GraphQLFileType;
import com.intellij.lang.jsgraphql.ide.injection.GraphQLInjectedLanguage;
import com.intellij.lang.jsgraphql.ide.search.GraphQLFileTypesProvider;
import consulo.annotation.component.ExtensionImpl;
import consulo.index.io.DataIndexer;
import consulo.index.io.EnumeratorStringDescriptor;
import consulo.index.io.ID;
import consulo.index.io.KeyDescriptor;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFile;
import consulo.language.psi.PsiLanguageInjectionHost;
import consulo.language.psi.PsiRecursiveElementVisitor;
import consulo.language.psi.stub.FileBasedIndex;
import consulo.language.psi.stub.FileContent;
import consulo.language.psi.stub.ScalarIndexExtension;
import consulo.util.lang.ref.Ref;

import java.util.Collections;
import java.util.Map;

/**
 * Indexes files which contain GraphQL Injection to enable discovery of type definitions written using injected Schema IDL.
 */
@ExtensionImpl
public final class GraphQLInjectionIndex extends ScalarIndexExtension<String> {

  public static final ID<String, Void> NAME = ID.create(GraphQLInjectionIndex.class.getName());
  public static final String INJECTION_MARKER = "true";

  private static final Map<String, Void> INJECTED_KEY = Collections.singletonMap(INJECTION_MARKER, null);
  public static final int VERSION = 3;

  private final DataIndexer<String, Void, FileContent> myDataIndexer = inputData -> {
    PsiFile psiFile = inputData.getPsiFile();

    final Ref<Boolean> isInjected = new Ref<>(Boolean.FALSE);
    psiFile.accept(new PsiRecursiveElementVisitor() {
      @Override
      public void visitElement(PsiElement element) {
        if (element instanceof PsiLanguageInjectionHost) {
          GraphQLInjectedLanguage injectedLanguage = GraphQLInjectedLanguage.forElement(element);
          if (injectedLanguage != null && injectedLanguage.isLanguageInjectionTarget(element)) {
            isInjected.set(Boolean.TRUE);
          }
        }
        else if (isInjected.get() == Boolean.FALSE) {
          // visit deeper until injection found
          super.visitElement(element);
        }
      }
    });
    return isInjected.get() == Boolean.FALSE ? Collections.emptyMap() : INJECTED_KEY;
  };

  @Override
  public ID<String, Void> getName() {
    return NAME;
  }

  @Override
  public DataIndexer<String, Void, FileContent> getIndexer() {
    return myDataIndexer;
  }

  @Override
  public KeyDescriptor<String> getKeyDescriptor() {
    return EnumeratorStringDescriptor.INSTANCE;
  }

  @Override
  public FileBasedIndex.InputFilter getInputFilter() {
    return (project, file) -> file.getFileType() != GraphQLFileType.INSTANCE &&
                              GraphQLFileTypesProvider.getService().isAcceptedFile(file);
  }

  @Override
  public boolean dependsOnFileContent() {
    return true;
  }

  @Override
  public int getVersion() {
    return GraphQLIndexUtil.INDEX_BASE_VERSION + VERSION;
  }
}
