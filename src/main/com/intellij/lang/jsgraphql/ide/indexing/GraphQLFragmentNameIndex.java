/*
 * Copyright (c) 2019-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.indexing;

import com.intellij.lang.jsgraphql.ide.injection.GraphQLInjectionUtils;
import com.intellij.lang.jsgraphql.ide.search.GraphQLFileTypesProvider;
import com.intellij.lang.jsgraphql.psi.GraphQLDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLFragmentDefinition;
import consulo.annotation.component.ExtensionImpl;
import consulo.index.io.BooleanDataDescriptor;
import consulo.index.io.DataIndexer;
import consulo.index.io.EnumeratorStringDescriptor;
import consulo.index.io.ID;
import consulo.index.io.KeyDescriptor;
import consulo.index.io.data.DataExternalizer;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFile;
import consulo.language.psi.PsiLanguageInjectionHost;
import consulo.language.psi.PsiRecursiveElementVisitor;
import consulo.language.psi.stub.FileBasedIndex;
import consulo.language.psi.stub.FileBasedIndexExtension;
import consulo.language.psi.stub.FileContent;
import consulo.util.lang.StringUtil;
import consulo.util.lang.ref.Ref;

import java.util.Collections;

/**
 * Index for processing files that contain one or more GraphQL fragment definitions
 */
@ExtensionImpl
public final class GraphQLFragmentNameIndex extends FileBasedIndexExtension<String, Boolean> {

  public static final ID<String, Boolean> NAME = ID.create("GraphQLFragmentNameIndex");

  public static final String HAS_FRAGMENTS = "fragments";
  public static final int VERSION = 1;

  private static final String FRAGMENT_MARKER = "fragment ";

  private final DataIndexer<String, Boolean, FileContent> myDataIndexer = inputData -> {
    if (!StringUtil.contains(inputData.getContentAsText(), FRAGMENT_MARKER)) {
      return Collections.emptyMap();
    }

    PsiFile psiFile = inputData.getPsiFile();

    Ref<Boolean> hasFragments = Ref.create(false);
    PsiRecursiveElementVisitor identifierVisitor = new PsiRecursiveElementVisitor() {
      @Override
      public void visitElement(PsiElement element) {
        if (hasFragments.get()) {
          // done
          return;
        }
        if (element instanceof GraphQLDefinition) {
          if (element instanceof GraphQLFragmentDefinition) {
            hasFragments.set(true);
          }
          return; // no need to visit deeper than definitions since fragments are top level
        }
        else if (element instanceof PsiLanguageInjectionHost host) {
          if (GraphQLInjectionUtils.visitInjectionAsRawText(host, this)) {
            return;
          }
        }

        super.visitElement(element);
      }
    };

    psiFile.accept(identifierVisitor);

    if (hasFragments.get()) {
      return Collections.singletonMap(HAS_FRAGMENTS, true);
    }
    else {
      return Collections.emptyMap();
    }
  };

  @Override
  public ID<String, Boolean> getName() {
    return NAME;
  }

  @Override
  public DataIndexer<String, Boolean, FileContent> getIndexer() {
    return myDataIndexer;
  }

  @Override
  public KeyDescriptor<String> getKeyDescriptor() {
    return new EnumeratorStringDescriptor();
  }

  @Override
  public DataExternalizer<Boolean> getValueExternalizer() {
    return BooleanDataDescriptor.INSTANCE;
  }

  @Override
  public int getVersion() {
    return GraphQLIndexUtil.INDEX_BASE_VERSION + VERSION;
  }

  @Override
  public FileBasedIndex.InputFilter getInputFilter() {
    return (project, file) -> GraphQLFileTypesProvider.getService().isAcceptedFile(file);
  }

  @Override
  public boolean dependsOnFileContent() {
    return true;
  }
}
