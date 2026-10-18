package com.intellij.lang.jsgraphql.ide.microservices;

import com.intellij.lang.jsgraphql.icons.GraphQLIcons;
import com.intellij.lang.jsgraphql.psi.GraphQLFile;
import com.intellij.lang.jsgraphql.psi.GraphQLNamedTypeDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLTypeNameDefinition;
import consulo.annotation.access.RequiredReadAction;
import consulo.language.psi.util.PsiTreeUtil;
import consulo.localize.LocalizeValue;
import consulo.navigation.ItemPresentation;
import consulo.ui.ex.tree.PresentationData;

public class TypeNameDefinitionEndpoint extends GraphQLEndpoint {
  private final GraphQLTypeNameDefinition myType;

  public TypeNameDefinitionEndpoint(GraphQLTypeNameDefinition type) {
    super(type);
    myType = type;
  }

  public GraphQLTypeNameDefinition getType() {
    return myType;
  }

  @RequiredReadAction
  @Override
  public ItemPresentation getEndpointPresentation(GraphQLFile group) {
    GraphQLNamedTypeDefinition typeDefinition = PsiTreeUtil.getParentOfType(myType, GraphQLNamedTypeDefinition.class);
    GraphQLTypeNameDefinition typeNameDefinition = typeDefinition != null ? typeDefinition.getTypeNameDefinition() : null;
    String definitionName = typeNameDefinition != null ? typeNameDefinition.getName() : null;
    String typeName = definitionName != null ? definitionName : "Unknown";
    return new PresentationData(LocalizeValue.of(typeName), group.getName(), GraphQLIcons.FILE, null);
  }
}
