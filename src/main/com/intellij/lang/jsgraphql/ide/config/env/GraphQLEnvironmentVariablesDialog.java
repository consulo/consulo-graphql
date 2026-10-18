package com.intellij.lang.jsgraphql.ide.config.env;

import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import consulo.execution.configuration.EnvironmentVariable;
import consulo.execution.ui.awt.EnvVariablesTable;
import consulo.execution.ui.awt.StringWithNewLinesCellEditor;
import consulo.project.Project;
import consulo.ui.ex.awt.AnActionButton;
import consulo.ui.ex.awt.DialogWrapper;
import consulo.ui.ex.awt.JBCurrentTheme;
import consulo.ui.ex.awt.ToolbarDecorator;
import consulo.ui.ex.awt.table.JBTable;
import consulo.ui.ex.awt.table.ListTableModel;
import consulo.ui.ex.awt.table.TableView;
import consulo.util.lang.StringUtil;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableCellEditor;
import javax.swing.table.TableCellRenderer;
import java.awt.*;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class GraphQLEnvironmentVariablesDialog extends DialogWrapper {
  private final GraphQLEnvironmentSnapshot environment;
  private final VirtualFile configFileOrDir;
  private final boolean onlyEmpty;
  private final @Nullable Collection<String> nameFilter;

  private final GraphQLConfigEnvironment env;

  private final EnvVariablesTable table;

  public GraphQLEnvironmentVariablesDialog(Project project,
                                           GraphQLEnvironmentSnapshot environment,
                                           VirtualFile configFileOrDir,
                                           boolean onlyEmpty) {
    this(project, environment, configFileOrDir, onlyEmpty, null);
  }

  public GraphQLEnvironmentVariablesDialog(Project project,
                                           GraphQLEnvironmentSnapshot environment,
                                           VirtualFile configFileOrDir,
                                           boolean onlyEmpty,
                                           @Nullable Collection<String> nameFilter) {
    super(project);
    this.environment = environment;
    this.configFileOrDir = configFileOrDir;
    this.onlyEmpty = onlyEmpty;
    this.nameFilter = nameFilter;

    env = GraphQLConfigEnvironment.getInstance(project);

    table = createVariablesTable();

    setTitle(GraphQLLocalize.graphqlEnvironmentVariablesDialogTitle());
    init();
  }

  @Override
  protected JComponent createCenterPanel() {
    JPanel panel = new JPanel(new BorderLayout());
    panel.add(table.getComponent(), BorderLayout.CENTER);
    return panel;
  }

  @Override
  protected void doOKAction() {
    Map<String, @Nullable String> newVariables = new LinkedHashMap<>();
    for (EnvironmentVariable variable : table.getEnvironmentVariables()) {
      if (!StringUtil.isEmptyOrSpaces(variable.getName())) {
        newVariables.put(variable.getName(), variable.getValue());
      }
    }
    env.setExplicitVariables(newVariables, configFileOrDir);

    super.doOKAction();
  }

  @Override
  protected String getDimensionServiceKey() {
    return "GraphQLEnvironmentVariablesDialog";
  }

  @Override
  public Dimension getInitialSize() {
    Dimension initialSize = super.getInitialSize();
    return initialSize != null ? initialSize : new Dimension(500, 500);
  }

  private EnvVariablesTable createVariablesTable() {
    List<EnvironmentVariable> list = new ArrayList<>();
    for (Map.Entry<String, @Nullable String> entry : environment.getVariables().entrySet()) {
      if (nameFilter != null && !nameFilter.contains(entry.getKey())) {
        continue;
      }
      if (onlyEmpty && !StringUtil.isEmptyOrSpaces(entry.getValue())) {
        continue;
      }
      list.add(new EnvironmentVariable(entry.getKey(), env.getExplicitVariable(entry.getKey(), configFileOrDir), false));
    }
    return new MyEnvVariablesTable(list);
  }

  private final class MyEnvVariablesTable extends EnvVariablesTable {
    private MyEnvVariablesTable(List<EnvironmentVariable> list) {
      TableView<EnvironmentVariable> tableView = getTableView();
      tableView.setPreferredScrollableViewportSize(new Dimension(
        tableView.getPreferredScrollableViewportSize().width,
        tableView.getRowHeight() * JBTable.PREFERRED_SCROLLABLE_VIEWPORT_HEIGHT_IN_ROWS
      ));
      hideButton(ToolbarDecorator.findAddButton(getComponent()));
      hideButton(ToolbarDecorator.findRemoveButton(getComponent()));
      setValues(list);
    }

    private void hideButton(@Nullable AnActionButton button) {
      if (button != null) {
        button.setVisible(false);
      }
    }

    @Override
    protected ListTableModel createListModel() {
      return new ListTableModel<EnvironmentVariable>(new MyNameColumnInfo(), new MyValueColumnInfo());
    }

    private final class MyNameColumnInfo extends ElementsColumnInfoBase<EnvironmentVariable> {
      private MyNameColumnInfo() {
        super("Name");
      }

      @Override
      public @Nullable String valueOf(EnvironmentVariable environmentVariable) {
        return environmentVariable.getName();
      }

      @Override
      public boolean isCellEditable(EnvironmentVariable environmentVariable) {
        return false;
      }

      @Override
      protected @Nullable String getDescription(EnvironmentVariable environmentVariable) {
        return environmentVariable.getDescription();
      }
    }

    private final class MyValueColumnInfo extends ElementsColumnInfoBase<EnvironmentVariable> {
      private final DefaultTableCellRenderer myModifiedRenderer = new DefaultTableCellRenderer() {
        @Override
        public Component getTableCellRendererComponent(JTable table,
                                                       Object value,
                                                       boolean isSelected,
                                                       boolean hasFocus,
                                                       int row,
                                                       int column) {
          Component component = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
          component.setFont(component.getFont().deriveFont(Font.BOLD));
          if (!hasFocus && !isSelected) {
            component.setForeground(JBCurrentTheme.Link.Foreground.ENABLED);
          }
          return component;
        }
      };

      private MyValueColumnInfo() {
        super("Value");
      }

      @Override
      public @Nullable String valueOf(EnvironmentVariable environmentVariable) {
        return environmentVariable.getValue();
      }

      @Override
      public boolean isCellEditable(EnvironmentVariable environmentVariable) {
        return !environmentVariable.getIsPredefined();
      }

      @Override
      public void setValue(EnvironmentVariable environmentVariable, String s) {
        if (s.equals(valueOf(environmentVariable))) {
          return;
        }
        environmentVariable.setValue(s);
        setModified();
      }

      @Override
      protected @Nullable String getDescription(EnvironmentVariable environmentVariable) {
        return environmentVariable.getDescription();
      }

      @Override
      public TableCellEditor getEditor(EnvironmentVariable variable) {
        StringWithNewLinesCellEditor editor = new StringWithNewLinesCellEditor();
        editor.setClickCountToStart(1);
        return editor;
      }

      @Override
      public TableCellRenderer getCustomizedRenderer(EnvironmentVariable o, TableCellRenderer renderer) {
        boolean showModified;
        if (onlyEmpty) {
          showModified = o.getValue() != null;
        }
        else {
          showModified = !Objects.equals(environment.getVariables().get(o.getName()), o.getValue());
        }

        return showModified ? myModifiedRenderer : renderer;
      }
    }
  }
}
