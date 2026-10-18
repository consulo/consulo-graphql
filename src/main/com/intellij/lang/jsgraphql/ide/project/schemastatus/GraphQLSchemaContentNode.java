/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.project.schemastatus;

import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import com.intellij.lang.jsgraphql.schema.GraphQLSchemaInfo;
import com.intellij.lang.jsgraphql.types.language.AbstractNode;
import com.intellij.lang.jsgraphql.types.language.DirectiveDefinition;
import com.intellij.lang.jsgraphql.types.language.EnumTypeDefinition;
import com.intellij.lang.jsgraphql.types.language.InputObjectTypeDefinition;
import com.intellij.lang.jsgraphql.types.language.InterfaceTypeDefinition;
import com.intellij.lang.jsgraphql.types.language.NamedNode;
import com.intellij.lang.jsgraphql.types.language.ObjectTypeDefinition;
import com.intellij.lang.jsgraphql.types.language.ScalarTypeDefinition;
import com.intellij.lang.jsgraphql.types.language.SourceLocation;
import com.intellij.lang.jsgraphql.types.language.TypeDefinition;
import com.intellij.lang.jsgraphql.types.language.UnionTypeDefinition;
import com.intellij.lang.jsgraphql.types.schema.idl.ScalarInfo;
import com.intellij.lang.jsgraphql.types.schema.idl.TypeDefinitionRegistry;
import consulo.platform.base.icon.PlatformIconGroup;
import consulo.project.Project;
import consulo.ui.ex.SimpleTextAttributes;
import consulo.ui.ex.awt.ColoredListCellRenderer;
import consulo.ui.ex.awt.tree.CachingSimpleNode;
import consulo.ui.ex.awt.tree.SimpleNode;
import consulo.ui.ex.awt.tree.SimpleTree;
import consulo.ui.ex.popup.JBPopupFactory;
import org.jspecify.annotations.Nullable;

import javax.swing.JList;
import java.awt.event.InputEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Tree node which provides schema statistics
 */
public class GraphQLSchemaContentNode extends CachingSimpleNode {

  private final Project myProject;
  private final GraphQLSchemaInfo validatedSchema;

  public GraphQLSchemaContentNode(Project project, SimpleNode parent, GraphQLSchemaInfo validatedSchema) {
    super(project, parent);
    myProject = project;
    this.validatedSchema = validatedSchema;

    List<String> parts = new ArrayList<>();
    TypeDefinitionRegistry registry = validatedSchema.getRegistry();
    parts.add(GraphQLLocalize.graphqlToolwindowSchemaContentTypesCount(
      registry.getTypes(ObjectTypeDefinition.class).size()
    ).get());
    parts.add(GraphQLLocalize.graphqlToolwindowSchemaContentInterfacesCount(
      registry.getTypes(InterfaceTypeDefinition.class).size()
    ).get());
    parts.add(GraphQLLocalize.graphqlToolwindowSchemaContentInputsCount(
      registry.getTypes(InputObjectTypeDefinition.class).size()
    ).get());
    parts.add(GraphQLLocalize.graphqlToolwindowSchemaContentEnumsCount(
      registry.getTypes(EnumTypeDefinition.class).size()
    ).get());
    parts.add(GraphQLLocalize.graphqlToolwindowSchemaContentUnionsCount(
      registry.getTypes(UnionTypeDefinition.class).size()
    ).get());
    parts.add(GraphQLLocalize.graphqlToolwindowSchemaContentScalarsCount(
      registry.scalars().size() - ScalarInfo.GRAPHQL_SPECIFICATION_SCALARS.size()
    ).get());
    parts.add(GraphQLLocalize.graphqlToolwindowSchemaContentDirectivesCount(
      registry.getDirectiveDefinitions().size()
    ).get());

    myName = GraphQLLocalize.graphqlToolwindowSchemaContentNodeName().get();

    List<String> nonEmptyParts = parts.stream().filter(it -> it.charAt(0) != '0').toList();
    String locationDelimiter = "- ";
    if (!nonEmptyParts.isEmpty()) {
      getTemplatePresentation().setLocationString(locationDelimiter + String.join(", ", nonEmptyParts));
    }
    else {
      getTemplatePresentation().setLocationString(
        locationDelimiter + GraphQLLocalize.graphqlToolwindowSchemaContentEmptyNodeTooltip().get());
    }

    getTemplatePresentation().setTooltip(GraphQLLocalize.graphqlTooltipSearchSchemaRegistry().get());
    setIcon(PlatformIconGroup.nodesModulegroup());
  }

  @Override
  public void handleDoubleClickOrEnter(SimpleTree tree, InputEvent inputEvent) {
    List<String> names = new ArrayList<>();
    TypeDefinitionRegistry registry = validatedSchema.getRegistry();
    for (TypeDefinition<?> typeDefinition : registry.types().values()) {
      names.add(typeDefinition.getName());
    }
    for (ScalarTypeDefinition scalarTypeDefinition : registry.scalars().values()) {
      names.add(scalarTypeDefinition.getName());
    }
    for (DirectiveDefinition directiveDefinition : registry.getDirectiveDefinitions().values()) {
      names.add(directiveDefinition.getName());
    }

    List<Object> elements = new ArrayList<>();
    for (String name : names) {
      elements.add(getElementByName(name));
    }

    SimpleNode parent = getParent();
    String parentName = parent != null ? parent.getName() : null;

    JBPopupFactory.getInstance()
      .createPopupChooserBuilder(elements)
      .setTitle(GraphQLLocalize.graphqlSearchSchemaRegistry0(parentName != null ? parentName : "").get())
      .setNamerForFiltering(element -> {
        String elementName = getElementName(element);
        return elementName != null ? elementName : String.valueOf(element);
      })
      .setRenderer(new ColoredListCellRenderer<Object>() {
        @Override
        protected void customizeCellRenderer(
          JList<?> list,
          @Nullable Object value,
          int index,
          boolean selected,
          boolean hasFocus
        ) {
          String elementName = value != null ? getElementName(value) : null;
          if (elementName == null) {
            return;
          }
          append(elementName);
          if (!(value instanceof AbstractNode<?> node)) {
            return;
          }
          SourceLocation sourceLocation = node.getSourceLocation();
          String sourceName = sourceLocation != null ? sourceLocation.getSourceName() : null;
          if (sourceName == null) {
            return;
          }
          sourceName = sourceName.substring(sourceName.lastIndexOf('/') + 1);
          append(" - " + sourceName, SimpleTextAttributes.GRAYED_ATTRIBUTES);
        }
      })
      .setItemChosenCallback(element -> {
        if (element instanceof AbstractNode<?> node) {
          SourceLocation sourceLocation = node.getSourceLocation();
          if (sourceLocation != null && sourceLocation.getSourceName() != null) {
            GraphQLTreeNodeNavigationUtil.openSourceLocation(myProject, sourceLocation, true);
          }
        }
      })
      .createPopup()
      .showCenteredInCurrentWindow(myProject);
  }

  private Object getElementByName(String name) {
    TypeDefinitionRegistry registry = validatedSchema.getRegistry();
    Optional<TypeDefinition> type = registry.getType(name);
    if (type.isPresent()) {
      return type.get();
    }
    ScalarTypeDefinition scalarTypeDefinition = registry.scalars().get(name);
    if (scalarTypeDefinition != null) {
      return scalarTypeDefinition;
    }
    Optional<DirectiveDefinition> directiveDefinition = registry.getDirectiveDefinition(name);
    if (directiveDefinition.isPresent()) {
      return directiveDefinition.get();
    }
    else {
      return name;
    }
  }

  private static @Nullable String getElementName(Object element) {
    return element instanceof NamedNode<?> namedNode ? namedNode.getName() : null;
  }

  @Override
  public SimpleNode[] buildChildren() {
    return NO_CHILDREN;
  }

  @Override
  public boolean isAlwaysLeaf() {
    return true;
  }
}
