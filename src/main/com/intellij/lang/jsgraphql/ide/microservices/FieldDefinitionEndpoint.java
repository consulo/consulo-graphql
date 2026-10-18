package com.intellij.lang.jsgraphql.ide.microservices;

import com.intellij.lang.jsgraphql.icons.GraphQLIcons;
import com.intellij.lang.jsgraphql.psi.GraphQLFieldDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLFile;
import com.intellij.lang.jsgraphql.psi.GraphQLNamedTypeDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLTypeNameDefinition;
import consulo.annotation.access.RequiredReadAction;
import consulo.language.psi.util.PsiTreeUtil;
import consulo.localize.LocalizeValue;
import consulo.navigation.ItemPresentation;
import consulo.ui.ex.tree.PresentationData;

public class FieldDefinitionEndpoint extends GraphQLEndpoint {
  private final GraphQLFieldDefinition myField;

  public FieldDefinitionEndpoint(GraphQLFieldDefinition field) {
    super(field);
    myField = field;
  }

  public GraphQLFieldDefinition getField() {
    return myField;
  }

  @RequiredReadAction
  @Override
  public ItemPresentation getEndpointPresentation(GraphQLFile group) {
    String fieldName = myField.getName();
    String name = fieldName != null ? fieldName : "Unknown";
    GraphQLNamedTypeDefinition typeDefinition = PsiTreeUtil.getParentOfType(myField, GraphQLNamedTypeDefinition.class);
    GraphQLTypeNameDefinition typeNameDefinition = typeDefinition != null ? typeDefinition.getTypeNameDefinition() : null;
    String definitionName = typeNameDefinition != null ? typeNameDefinition.getName() : null;
    String typeName = definitionName != null ? definitionName : "Unknown";
    return new PresentationData(LocalizeValue.of(typeName + "." + name), group.getName(), GraphQLIcons.FILE, null);
  }
}
