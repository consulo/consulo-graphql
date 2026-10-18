/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql;

import consulo.annotation.component.ExtensionImpl;
import consulo.language.Language;
import consulo.language.ast.ASTNode;
import consulo.language.parser.ParserDefinition;
import consulo.language.parser.PsiParser;
import com.intellij.lang.jsgraphql.psi.GraphQLElementTypes;
import com.intellij.lang.jsgraphql.psi.GraphQLExtendedElementTypes;
import com.intellij.lang.jsgraphql.psi.GraphQLFile;
import com.intellij.lang.jsgraphql.psi.impl.GraphQLElementTypesFactory;
import consulo.language.lexer.Lexer;
import consulo.util.dataholder.Key;
import consulo.language.file.FileViewProvider;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFile;
import consulo.language.ast.IFileElementType;
import consulo.language.ast.TokenSet;
import consulo.language.version.LanguageVersion;

@ExtensionImpl
public final class GraphQLParserDefinition implements ParserDefinition {

  public static final Key<Boolean> GRAPHQL_ACTIVATED = Key.create("graphql.activated");

  public static final IFileElementType FILE = new IFileElementType("GRAPHQL", GraphQLLanguage.INSTANCE);

  @Override
  public Language getLanguage() {
    return GraphQLLanguage.INSTANCE;
  }

  @Override
  public Lexer createLexer(LanguageVersion languageVersion) {
    return new GraphQLLexerAdapter();
  }

  @Override
  public TokenSet getWhitespaceTokens(LanguageVersion languageVersion) {
    return GraphQLExtendedElementTypes.WHITE_SPACES;
  }

  @Override
  public TokenSet getCommentTokens(LanguageVersion languageVersion) {
    return GraphQLExtendedElementTypes.COMMENTS;
  }

  @Override
  public TokenSet getStringLiteralElements(LanguageVersion languageVersion) {
    return GraphQLExtendedElementTypes.STRING_LITERALS;
  }

  @Override
  public PsiParser createParser(LanguageVersion languageVersion) {
    return new GraphQLParser();
  }

  @Override
  public IFileElementType getFileNodeType() {
    return FILE;
  }

  @Override
  public PsiFile createFile(FileViewProvider viewProvider) {
    return new GraphQLFile(viewProvider);
  }

  @Override
  public SpaceRequirements spaceExistenceTypeBetweenTokens(ASTNode left, ASTNode right) {
    return SpaceRequirements.MAY;
  }

  @Override
  public PsiElement createElement(ASTNode node) {
    return GraphQLElementTypesFactory.createElement(node);
  }
}
