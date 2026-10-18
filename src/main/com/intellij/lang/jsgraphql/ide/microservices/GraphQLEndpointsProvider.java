package com.intellij.lang.jsgraphql.ide.microservices;

import com.intellij.lang.jsgraphql.GraphQLFileType;
import com.intellij.lang.jsgraphql.GraphQLLanguage;
import com.intellij.lang.jsgraphql.icons.GraphQLIcons;
import com.intellij.lang.jsgraphql.psi.GraphQLDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLFieldDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLFieldsDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLFile;
import com.intellij.lang.jsgraphql.psi.GraphQLObjectTypeDefinition;
import com.intellij.lang.jsgraphql.psi.GraphQLTypeNameDefinition;
import consulo.annotation.access.RequiredReadAction;
import consulo.annotation.component.ExtensionImpl;
import consulo.application.ReadAction;
import consulo.component.util.ModificationTracker;
import consulo.endpoint.EndpointFilter;
import consulo.endpoint.EndpointProvider;
import consulo.endpoint.EndpointType;
import consulo.endpoint.FrameworkPresentation;
import consulo.endpoint.ModuleEndpointFilter;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFile;
import consulo.language.psi.PsiManager;
import consulo.language.psi.PsiModificationTracker;
import consulo.language.psi.scope.GlobalSearchScope;
import consulo.language.psi.search.FileTypeIndex;
import consulo.module.Module;
import consulo.navigation.ItemPresentation;
import consulo.project.Project;
import consulo.virtualFileSystem.VirtualFile;
import jakarta.inject.Inject;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@ExtensionImpl
public class GraphQLEndpointsProvider implements EndpointProvider<GraphQLFile, GraphQLEndpoint> {
  private static final List<String> FIELD_ENDPOINT_TYPES = List.of("Query", "Mutation");
  private static final List<String> OPERATION_TYPES = List.of("Query", "Mutation", "Subscription");

  private final Project myProject;

  private final FrameworkPresentation myPresentation = new FrameworkPresentation("GraphQL", "GraphQL", GraphQLIcons.FILE);

  @Inject
  public GraphQLEndpointsProvider(Project project) {
    myProject = project;
  }

  @Override
  public EndpointType getEndpointType() {
    return EndpointType.GRAPH_QL_TYPE;
  }

  @Override
  public FrameworkPresentation getPresentation() {
    return myPresentation;
  }

  @Override
  public Status getStatus() {
    return ReadAction.compute(() -> !getGraphQLFiles(myProject).isEmpty()) ? Status.HAS_ENDPOINTS : Status.UNAVAILABLE;
  }

  @RequiredReadAction
  private static Collection<VirtualFile> getGraphQLFiles(Project project) {
    return FileTypeIndex.getFiles(GraphQLFileType.INSTANCE, GlobalSearchScope.allScope(project));
  }

  @RequiredReadAction
  private static Collection<VirtualFile> getGraphQLFiles(Module module) {
    return FileTypeIndex.getFiles(GraphQLFileType.INSTANCE, GlobalSearchScope.moduleContentScope(module));
  }

  @RequiredReadAction
  @Override
  public Iterable<GraphQLFile> getEndpointGroups(EndpointFilter filter) {
    if (!(filter instanceof ModuleEndpointFilter moduleFilter)) {
      return List.of();
    }

    Module module = moduleFilter.getModule();
    Collection<VirtualFile> qlFiles = getGraphQLFiles(module);
    if (qlFiles.isEmpty()) {
      return List.of();
    }

    PsiManager psiManager = PsiManager.getInstance(myProject);
    List<GraphQLFile> groups = new ArrayList<>();
    for (VirtualFile qlFile : qlFiles) {
      PsiFile psiFile = psiManager.findFile(qlFile);
      if (psiFile instanceof GraphQLFile graphQLFile) {
        groups.add(graphQLFile);
      }
    }
    return groups;
  }

  @RequiredReadAction
  @Override
  public Iterable<GraphQLEndpoint> getEndpoints(GraphQLFile group) {
    List<GraphQLTypeNameDefinition> definitions = getGraphQLTypeNameDefinitions(group);

    Set<GraphQLEndpoint> endpoints = new HashSet<>();
    for (GraphQLTypeNameDefinition definition : definitions) {
      if (!FIELD_ENDPOINT_TYPES.contains(definition.getName())) {
        continue;
      }
      if (!(definition.getParent() instanceof GraphQLObjectTypeDefinition objectTypeDefinition)) {
        continue;
      }
      GraphQLFieldsDefinition fieldsDefinition = objectTypeDefinition.getFieldsDefinition();
      if (fieldsDefinition == null) {
        continue;
      }
      for (GraphQLFieldDefinition fieldDefinition : fieldsDefinition.getFieldDefinitionList()) {
        endpoints.add(new FieldDefinitionEndpoint(fieldDefinition));
      }
    }
    for (GraphQLTypeNameDefinition definition : definitions) {
      if (!OPERATION_TYPES.contains(definition.getName())) {
        endpoints.add(new TypeNameDefinitionEndpoint(definition));
      }
    }

    return endpoints;
  }

  @RequiredReadAction
  private static List<GraphQLTypeNameDefinition> getGraphQLTypeNameDefinitions(GraphQLFile group) {
    List<GraphQLTypeNameDefinition> result = new ArrayList<>();
    for (GraphQLDefinition definition : group.getDefinitions()) {
      if (definition instanceof GraphQLObjectTypeDefinition objectTypeDefinition) {
        GraphQLTypeNameDefinition typeNameDefinition = objectTypeDefinition.getTypeNameDefinition();
        if (typeNameDefinition != null) {
          result.add(typeNameDefinition);
        }
      }
    }
    return result;
  }

  @RequiredReadAction
  @Override
  public boolean isValidEndpoint(GraphQLFile group, GraphQLEndpoint endpoint) {
    return endpoint.isValidEndpoint();
  }

  @RequiredReadAction
  @Override
  public ItemPresentation getEndpointPresentation(GraphQLFile group, GraphQLEndpoint endpoint) {
    return endpoint.getEndpointPresentation(group);
  }

  @Override
  public ModificationTracker getModificationTracker() {
    return PsiModificationTracker.getInstance(myProject).forLanguage(GraphQLLanguage.INSTANCE);
  }

  @Override
  public @Nullable PsiElement getDocumentationElement(GraphQLFile group, GraphQLEndpoint endpoint) {
    return endpoint.getDocumentationElement();
  }
}
