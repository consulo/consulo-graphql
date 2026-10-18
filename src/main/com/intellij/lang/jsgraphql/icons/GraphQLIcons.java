/*
 *  Copyright (c) 2015-present, Jim Kynde Meyer
 *  All rights reserved.
 *
 *  This source code is licensed under the MIT license found in the
 *  LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.icons;

import com.intellij.lang.jsgraphql.icon.GraphQLIconGroup;
import consulo.platform.base.icon.PlatformIconGroup;
import consulo.ui.image.Image;
import consulo.ui.image.ImageEffects;

public final class GraphQLIcons {
  public static final Image FILE = GraphQLIconGroup.graphql();

  public static final class Logos {
    public static final Image GraphQL = FILE;
    public static final Image Relay = GraphQLIconGroup.relay();
    public static final Image Apollo = GraphQLIconGroup.apollo();
  }

  public static final class Files {
    public static final Image GraphQL = FILE;
    public static final Image GraphQLConfig = GraphQLIconGroup.graphql_config();
    public static final Image GraphQLSchema = GraphQLIconGroup.graphql_schema();
    public static final Image GraphQLScratch = ImageEffects.layered(GraphQL, PlatformIconGroup.actionsScratch());
  }

  public static final class UI {
    public static final Image GraphQLToolWindow = GraphQLIconGroup.graphql_tool_window();
    public static final Image GraphQLVariables = GraphQLIconGroup.variable();
    public static final Image GraphQLNode = GraphQLIconGroup.graphql_node();
  }

  public static final class Schema {
    public static final Image Field = GraphQLIconGroup.field();
    public static final Image Scalar = GraphQLIconGroup.scalar();
    public static final Image Enum = GraphQLIconGroup.enum_type();
    public static final Image Type = GraphQLIconGroup.type();
    public static final Image Interface = GraphQLIconGroup.interface_type();
    public static final Image Query = GraphQLIconGroup.query();
    public static final Image Attribute = GraphQLIconGroup.attribute();
    public static final Image Subscription = GraphQLIconGroup.subscription();
    public static final Image Mutation = GraphQLIconGroup.mutation();
    public static final Image Fragment = GraphQLIconGroup.fragment();
  }
}
