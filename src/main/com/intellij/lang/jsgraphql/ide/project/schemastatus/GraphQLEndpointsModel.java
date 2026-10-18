/*
 *  Copyright (c) 2015-present, Jim Kynde Meyer
 *  All rights reserved.
 *
 *  This source code is licensed under the MIT license found in the
 *  LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.project.schemastatus;

import com.intellij.lang.jsgraphql.ide.config.model.GraphQLConfigEndpoint;
import consulo.component.PropertiesComponent;
import consulo.ui.ex.awt.CollectionComboBoxModel;
import org.jspecify.annotations.Nullable;

import javax.swing.event.ListDataEvent;
import javax.swing.event.ListDataListener;
import java.util.ArrayList;
import java.util.List;

public class GraphQLEndpointsModel extends CollectionComboBoxModel<GraphQLConfigEndpoint> {
  private static final String INDEX_PROPERTY_NAME = GraphQLEndpointsModel.class.getName() + ".index";

  public GraphQLEndpointsModel(
    List<GraphQLConfigEndpoint> list,
    PropertiesComponent propertiesComponent
  ) {
    super(new ArrayList<>(list));

    if (!list.isEmpty()) {
      int defaultSelectedIndex = propertiesComponent.getInt(INDEX_PROPERTY_NAME + getConfigPathPersistenceKey(), 0);
      if (defaultSelectedIndex >= 0 && defaultSelectedIndex < list.size()) {
        setSelectedItem(list.get(defaultSelectedIndex));
      }
    }

    addListDataListener(new ListDataListener() {
      @Override
      public void intervalAdded(ListDataEvent listDataEvent) {
      }

      @Override
      public void intervalRemoved(ListDataEvent listDataEvent) {
      }

      @Override
      public void contentsChanged(ListDataEvent listDataEvent) {
        GraphQLConfigEndpoint selectedItem = getSelected();
        if (selectedItem != null) {
          propertiesComponent.setValue(
            INDEX_PROPERTY_NAME + getConfigPathPersistenceKey(),
            getInternalList().indexOf(selectedItem),
            0
          );
        }
      }
    });
  }

  public void reload(@Nullable List<GraphQLConfigEndpoint> newEndpoints) {
    List<GraphQLConfigEndpoint> items = getInternalList();
    if (!items.equals(newEndpoints)) {
      items.clear();
      if (newEndpoints != null) {
        items.addAll(newEndpoints);
      }
    }
    GraphQLConfigEndpoint selectedItem = getSelected();
    if (selectedItem == null) {
      // default to the first endpoint if one is available
      if (!items.isEmpty()) {
        setSelectedItem(items.get(0));
      }
    }
    else {
      // check that the selected endpoint is one of the available ones
      if (!items.contains(selectedItem)) {
        setSelectedItem(items.isEmpty() ? null : items.get(0));
      }
    }

    // we have to let components that bind to the model know that the model has been changed
    fireContentsChanged(this, -1, -1);
  }

  private String getConfigPathPersistenceKey() {
    if (getSize() > 0) {
      return ":" + getElementAt(0).getDir().getPath();
    }
    else {
      return "";
    }
  }
}
