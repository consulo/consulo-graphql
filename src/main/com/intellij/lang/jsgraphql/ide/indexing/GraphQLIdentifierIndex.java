/*
 * Copyright (c) 2019-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.indexing;

import com.intellij.json.psi.JsonElement;
import com.intellij.json.psi.JsonFile;
import com.intellij.json.psi.JsonObject;
import com.intellij.json.psi.JsonProperty;
import com.intellij.json.psi.JsonStringLiteral;
import com.intellij.lang.jsgraphql.ide.injection.GraphQLInjectionUtils;
import com.intellij.lang.jsgraphql.ide.search.GraphQLFileTypesProvider;
import com.intellij.lang.jsgraphql.psi.GraphQLIdentifier;
import consulo.annotation.component.ExtensionImpl;
import consulo.index.io.DataIndexer;
import consulo.index.io.EnumDataDescriptor;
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
import consulo.virtualFileSystem.fileType.FileType;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/**
 * Indexes GraphQL identifiers in GraphQL files, GraphQL injections, and JSON GraphQL introspection query result files.
 */
@ExtensionImpl
public final class GraphQLIdentifierIndex extends FileBasedIndexExtension<String, GraphQLIdentifierIndex.IdentifierKind> {

  public static final ID<String, IdentifierKind> NAME = ID.create("GraphQLIdentifierIndex");
  public static final int VERSION = 3;

  public enum IdentifierKind {
    IDENTIFIER_NAME
  }

  private final DataIndexer<String, IdentifierKind, FileContent> myDataIndexer = inputData -> {
    PsiFile psiFile = inputData.getPsiFile();

    final Map<String, IdentifierKind> identifiers = new HashMap<>();
    PsiRecursiveElementVisitor visitor = new PsiRecursiveElementVisitor() {
      @Override
      public void visitElement(PsiElement element) {
        if (element instanceof GraphQLIdentifier) {
          if (!GraphQLInjectionUtils.isTemplatePlaceholder(element)) {
            identifiers.put(element.getText(), IdentifierKind.IDENTIFIER_NAME);
          }
          return; // no need to visit deeper
        }
        else if (element instanceof JsonElement) {
          if (element instanceof JsonFile) {
            if (!isIntrospectionJsonFile((JsonFile)element)) {
              // no need to visit this JSON file as it's not an introspection file
              return;
            }
          }
          if (element instanceof JsonProperty jsonProperty) {
            // GraphQL identifiers in an introspection result are defined using "name" properties:
            // https://graphql.github.io/graphql-spec/June2018/#sec-Schema-Introspection
            if ("name".equals(jsonProperty.getName())) {
              if (jsonProperty.getValue() instanceof JsonStringLiteral) {
                identifiers.put(
                  ((JsonStringLiteral)jsonProperty.getValue()).getValue(),
                  IdentifierKind.IDENTIFIER_NAME
                );
              }
            }
          }
        }
        else if (element instanceof PsiLanguageInjectionHost host) {
          if (GraphQLInjectionUtils.visitInjectionAsRawText(host, this)) {
            return;
          }
        }

        super.visitElement(element);
      }
    };

    psiFile.accept(visitor);

    return identifiers;
  };

  private static boolean isIntrospectionJsonFile(JsonFile jsonFile) {
    for (PsiElement child : jsonFile.getChildren()) {
      if (child instanceof JsonObject) {
        JsonProperty dataProperty = ((JsonObject)child).findProperty("data");
        if (dataProperty != null) {
          if (dataProperty.getValue() instanceof JsonObject) {
            return ((JsonObject)dataProperty.getValue()).findProperty("__schema") != null;
          }
        }
        final JsonProperty schemaProperty = ((JsonObject)child).findProperty("__schema");
        if (schemaProperty != null) {
          return true;
        }
      }
    }
    return false;
  }

  @Override
  public ID<String, IdentifierKind> getName() {
    return NAME;
  }

  @Override
  public DataIndexer<String, IdentifierKind, FileContent> getIndexer() {
    return myDataIndexer;
  }

  @Override
  public KeyDescriptor<String> getKeyDescriptor() {
    return new EnumeratorStringDescriptor();
  }

  @Override
  public DataExternalizer<IdentifierKind> getValueExternalizer() {
    return new EnumDataDescriptor<>(IdentifierKind.class);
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

  @Override
  public Collection<FileType> getFileTypesWithSizeLimitNotApplicable() {
    return GraphQLIndexUtil.FILE_TYPES_WITH_IGNORED_SIZE_LIMIT;
  }
}
