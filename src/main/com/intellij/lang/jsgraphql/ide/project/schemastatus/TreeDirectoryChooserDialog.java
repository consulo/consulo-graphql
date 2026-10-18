/*
 * Copyright (c) 2018-present, Jim Kynde Meyer
 * All rights reserved.
 * <p>
 * This source code is licensed under the MIT license found in the
 * LICENSE file in the root directory of this source tree.
 */
package com.intellij.lang.jsgraphql.ide.project.schemastatus;

import consulo.annotation.access.RequiredReadAction;
import consulo.disposer.Disposable;
import consulo.disposer.Disposer;
import consulo.language.psi.PsiDirectory;
import consulo.language.psi.PsiManager;
import consulo.localize.LocalizeValue;
import consulo.module.content.ProjectRootManager;
import consulo.project.Project;
import consulo.project.ui.view.tree.AbstractTreeNode;
import consulo.project.ui.view.tree.AbstractTreeStructureBase;
import consulo.project.ui.view.tree.ProjectViewNode;
import consulo.project.ui.view.tree.PsiDirectoryNode;
import consulo.project.ui.view.tree.TreeStructureProvider;
import consulo.project.ui.view.tree.ViewSettings;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.ui.ex.awt.DialogWrapper;
import consulo.ui.ex.awt.JBUI;
import consulo.ui.ex.awt.ScrollPaneFactory;
import consulo.ui.ex.awt.event.DoubleClickListener;
import consulo.ui.ex.awt.speedSearch.TreeSpeedSearch;
import consulo.ui.ex.awt.tree.AsyncTreeModel;
import consulo.ui.ex.awt.tree.NodeRenderer;
import consulo.ui.ex.awt.tree.StructureTreeModel;
import consulo.ui.ex.awt.tree.Tree;
import consulo.ui.ex.awt.tree.TreeUtil;
import consulo.ui.ex.tree.PresentationData;
import consulo.virtualFileSystem.VirtualFile;
import consulo.virtualFileSystem.util.VirtualFileUtil;
import org.jspecify.annotations.Nullable;

import javax.swing.JComponent;
import javax.swing.JScrollPane;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeSelectionModel;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Directory picker for where to place a GraphQL schema configuration file.
 */
public class TreeDirectoryChooserDialog extends DialogWrapper {
  private final Project project;

  private final Disposable disposable = Disposable.newDisposable();

  private Tree tree;

  private @Nullable VirtualFile selectedFile;

  @RequiredUIAccess
  public TreeDirectoryChooserDialog(Project project, LocalizeValue title) {
    super(project, true);
    this.project = project;
    setTitle(title);
    init();
    handleSelectionChanged();
  }

  @Override
  protected JComponent createCenterPanel() {
    AbstractTreeStructureBase treeStructure = new AbstractTreeStructureBase(project) {
      private final ProjectRootsNode root = new ProjectRootsNode(project, DIRECTORY_VIEW_SETTINGS);

      @Override
      public Object getRootElement() {
        return root;
      }

      @Override
      public void commit() {
      }

      @Override
      public boolean hasSomethingToCommit() {
        return false;
      }

      @Override
      public @Nullable List<TreeStructureProvider> getProviders() {
        return null;
      }
    };

    StructureTreeModel<AbstractTreeStructureBase> model = new StructureTreeModel<>(treeStructure, disposable);

    tree = new Tree(new AsyncTreeModel(model, disposable));
    tree.setRootVisible(false);
    tree.expandRow(0);
    tree.getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
    tree.setCellRenderer(new NodeRenderer());

    JScrollPane scrollPane = ScrollPaneFactory.createScrollPane(tree);
    scrollPane.setPreferredSize(JBUI.size(500, 300));

    tree.addKeyListener(new KeyAdapter() {
      @Override
      public void keyPressed(KeyEvent e) {
        if (KeyEvent.VK_ENTER == e.getKeyCode()) {
          doOKAction();
        }
      }
    });

    new DoubleClickListener() {
      @Override
      protected boolean onDoubleClick(MouseEvent e) {
        TreePath path = tree.getPathForLocation(e.getX(), e.getY());
        if (path != null && tree.isPathSelected(path)) {
          doOKAction();
          return true;
        }
        return false;
      }
    }.installOn(tree);

    tree.addTreeSelectionListener(e -> handleSelectionChanged());
    TreeSpeedSearch.installOn(tree);
    return scrollPane;
  }

  private void handleSelectionChanged() {
    VirtualFile selection = calcSelectedClass();
    setOKActionEnabled(selection != null);
  }

  @Override
  protected void doOKAction() {
    selectedFile = calcSelectedClass();
    if (selectedFile == null) {
      return;
    }
    super.doOKAction();
  }

  @Override
  public void doCancelAction() {
    selectedFile = null;
    super.doCancelAction();
  }

  public @Nullable VirtualFile getSelectedDirectory() {
    VirtualFile file = selectedFile;
    if (file != null) {
      return file.isDirectory() ? file : file.getParent();
    }
    else {
      return null;
    }
  }

  private @Nullable VirtualFile calcSelectedClass() {
    TreePath path = tree.getSelectionPath();
    if (path == null) {
      return null;
    }
    ProjectViewNode<?> userObject = TreeUtil.getUserObject(ProjectViewNode.class, path.getLastPathComponent());
    if (userObject == null) {
      return null;
    }
    return userObject.getVirtualFile();
  }

  @Override
  protected void dispose() {
    Disposer.dispose(disposable);

    super.dispose();
  }

  @Override
  protected String getDimensionServiceKey() {
    return "#com.intellij.ide.util.TreeDirectoryChooserDialog";
  }

  @Override
  public JComponent getPreferredFocusedComponent() {
    return tree;
  }

  private static final ViewSettings DIRECTORY_VIEW_SETTINGS = new ViewSettings() {
    @Override
    public boolean isFlattenPackages() {
      return false;
    }

    @Override
    public boolean isShowMembers() {
      return false;
    }

    @Override
    public boolean isHideEmptyMiddlePackages() {
      return true;
    }

    @Override
    public boolean isAbbreviatePackageNames() {
      return false;
    }

    @Override
    public boolean isShowLibraryContents() {
      return false;
    }

    @Override
    public boolean isShowModules() {
      return false;
    }

    @Override
    public boolean isStructureView() {
      return false;
    }
  };

  private static final class ProjectRootsNode extends ProjectViewNode<Project> {
    private ProjectRootsNode(Project project, ViewSettings viewSettings) {
      super(project, project, viewSettings);
    }

    @RequiredReadAction
    @Override
    public Collection<? extends AbstractTreeNode> getChildren() {
      Project project = getValue();
      PsiManager psiManager = PsiManager.getInstance(project);
      List<AbstractTreeNode> children = new ArrayList<>();
      for (VirtualFile contentRoot : ProjectRootManager.getInstance(project).getContentRoots()) {
        PsiDirectory directory = psiManager.findDirectory(contentRoot);
        if (directory != null) {
          children.add(new PsiDirectoryNode(project, directory, getSettings()));
        }
      }
      return children;
    }

    @Override
    public boolean contains(VirtualFile file) {
      for (VirtualFile contentRoot : ProjectRootManager.getInstance(getValue()).getContentRoots()) {
        if (VirtualFileUtil.isAncestor(contentRoot, file, false)) {
          return true;
        }
      }
      return false;
    }

    @Override
    protected void update(PresentationData presentation) {
      presentation.setPresentableText(getValue().getName());
    }
  }
}
