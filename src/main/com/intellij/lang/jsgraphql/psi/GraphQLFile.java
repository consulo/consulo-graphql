/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.psi;

import com.intellij.lang.jsgraphql.GraphQLConstants;
import com.intellij.lang.jsgraphql.GraphQLFileType;
import com.intellij.lang.jsgraphql.GraphQLLanguage;
import com.intellij.lang.jsgraphql.schema.GraphQLPsiDocumentBuilder;
import com.intellij.lang.jsgraphql.types.language.Document;
import consulo.application.util.CachedValueProvider;
import consulo.language.file.FileViewProvider;
import consulo.language.impl.psi.PsiFileBase;
import consulo.language.psi.PsiElementVisitor;
import consulo.language.psi.PsiNamedElement;
import consulo.language.psi.util.LanguageCachedValueUtil;
import consulo.language.psi.util.PsiTreeUtil;
import consulo.util.collection.MultiMap;
import consulo.virtualFileSystem.fileType.FileType;

import java.util.Collection;

public class GraphQLFile extends PsiFileBase implements GraphQLElement {
  public GraphQLFile(FileViewProvider viewProvider) {
    super(viewProvider, GraphQLLanguage.INSTANCE);
  }

  @Override
  public FileType getFileType() {
    return GraphQLFileType.INSTANCE;
  }

  @Override
  public String toString() {
    return GraphQLConstants.GraphQL;
  }

  public void accept(GraphQLVisitor visitor) {
    visitor.visitGraphQLFile(this);
  }

  @Override
  public void accept(PsiElementVisitor visitor) {
    if (visitor instanceof GraphQLVisitor) {
      accept((GraphQLVisitor)visitor);
    }
    else {
      super.accept(visitor);
    }
  }

  public Collection<GraphQLDefinition> getDefinitions() {
    return LanguageCachedValueUtil.getCachedValue(this, () -> CachedValueProvider.Result.create(
      PsiTreeUtil.getChildrenOfTypeAsList(this, GraphQLDefinition.class), this));
  }

  public Collection<GraphQLTypeSystemDefinition> getTypeDefinitions() {
    return LanguageCachedValueUtil.getCachedValue(this, () -> CachedValueProvider.Result.create(
      PsiTreeUtil.getChildrenOfTypeAsList(this, GraphQLTypeSystemDefinition.class), this));
  }

  public MultiMap<String, PsiNamedElement> getNamedElements() {
    return LanguageCachedValueUtil.getCachedValue(this, () -> {
      MultiMap<String, PsiNamedElement> map = MultiMap.create();
      for (PsiNamedElement namedElement : PsiTreeUtil.collectElementsOfType(this, PsiNamedElement.class)) {
        String name = namedElement.getName();
        if (name != null) {
          map.putValue(name, namedElement);
        }
      }
      return CachedValueProvider.Result.create(map, this);
    });
  }

  public Document getDocument() {
    return LanguageCachedValueUtil.getCachedValue(this, () -> {
      Document document = new GraphQLPsiDocumentBuilder(this).createDocument();
      return CachedValueProvider.Result.createSingleDependency(document, this);
    });
  }
}
