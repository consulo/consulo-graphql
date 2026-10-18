package com.intellij.lang.jsgraphql.ide.config.env;

import com.intellij.lang.jsgraphql.ide.config.loader.GraphQLRawEndpoint;
import com.intellij.lang.jsgraphql.ide.config.loader.GraphQLRawProjectConfig;
import com.intellij.lang.jsgraphql.ide.config.loader.GraphQLRawSchemaPointer;
import consulo.project.Project;
import consulo.util.lang.StringUtil;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class GraphQLExpandVariableContext {
  private final Project project;
  private final VirtualFile dir;
  private final boolean isLegacy;
  private final GraphQLEnvironmentSnapshot environment;

  private final Map<Object, @Nullable Object> visited = new LinkedHashMap<>();
  private final GraphQLConfigEnvironmentParser parser;

  public GraphQLExpandVariableContext(Project project, VirtualFile dir, boolean isLegacy, GraphQLEnvironmentSnapshot environment) {
    this.project = project;
    this.dir = dir;
    this.isLegacy = isLegacy;
    this.environment = environment;
    this.parser = GraphQLConfigEnvironmentParser.getInstance(project);
  }

  public Project getProject() {
    return project;
  }

  public VirtualFile getDir() {
    return dir;
  }

  public boolean isLegacy() {
    return isLegacy;
  }

  public GraphQLEnvironmentSnapshot getEnvironment() {
    return environment;
  }

  public Map<Object, @Nullable Object> getVisited() {
    return visited;
  }

  public GraphQLConfigEnvironmentParser getParser() {
    return parser;
  }

  @SuppressWarnings("unchecked")
  public static <T> @Nullable T expandVariables(@Nullable T value, GraphQLExpandVariableContext context) {
    if (value == null) return null;

    if (context.getVisited().containsKey(value)) {
      return (T)context.getVisited().get(value);
    }

    Object result = expandVariable(value, context);
    context.getVisited().put(value, result);
    return (T)result;
  }

  public static Object expandVariable(Object value, GraphQLExpandVariableContext context) {
    if (value instanceof String string) {
      return context.getParser().interpolate(string, context.isLegacy(), varName ->
        context.getEnvironment().getVariables().get(varName)
      ).trim();
    }

    if (value instanceof Map<?, ?> map) {
      Map<Object, @Nullable Object> result = new LinkedHashMap<>();
      for (Map.Entry<?, ?> entry : map.entrySet()) {
        result.put(entry.getKey(), expandVariables(entry.getValue(), context));
      }
      return result;
    }

    if (value instanceof List<?> list) {
      List<@Nullable Object> result = new ArrayList<>(list.size());
      for (Object item : list) {
        result.add(expandVariables(item, context));
      }
      return result;
    }

    return value;
  }

  public static Collection<String> extractEnvironmentVariables(Project project, boolean isLegacy, @Nullable Object... items) {
    Set<String> variables = new LinkedHashSet<>();
    GraphQLConfigEnvironmentParser parser = GraphQLConfigEnvironmentParser.getInstance(project);
    Set<Object> visited = new LinkedHashSet<>();

    for (Object item : items) {
      visitObject(item, parser, isLegacy, variables, visited);
    }

    return variables;
  }

  private static void visitObject(@Nullable Object obj,
                                  GraphQLConfigEnvironmentParser parser,
                                  boolean isLegacy,
                                  Set<String> variables,
                                  Set<Object> visited) {
    if (obj == null || !visited.add(obj)) {
      return;
    }

    if (obj instanceof String string) {
      for (GraphQLConfigEnvironmentParser.GraphQLConfigVariableNode variable : parser.parse(string, isLegacy).getVariables()) {
        String name = variable.getName();
        if (!StringUtil.isEmpty(name)) {
          variables.add(name);
        }
      }
    }
    else if (obj instanceof Map<?, ?> map) {
      for (Object value : map.values()) {
        visitObject(value, parser, isLegacy, variables, visited);
      }
    }
    else if (obj instanceof List<?> list) {
      for (Object item : list) {
        visitObject(item, parser, isLegacy, variables, visited);
      }
    }
    else if (obj instanceof GraphQLRawProjectConfig config) {
      visitObject(config.getSchema(), parser, isLegacy, variables, visited);
      visitObject(config.getDocuments(), parser, isLegacy, variables, visited);
      visitObject(config.getInclude(), parser, isLegacy, variables, visited);
      visitObject(config.getExclude(), parser, isLegacy, variables, visited);
      visitObject(config.getExtensions(), parser, isLegacy, variables, visited);
    }
    else if (obj instanceof GraphQLRawSchemaPointer pointer) {
      visitObject(pointer.getPattern(), parser, isLegacy, variables, visited);
      visitObject(pointer.getHeaders(), parser, isLegacy, variables, visited);
      visitObject(pointer.getIntrospect(), parser, isLegacy, variables, visited);
    }
    else if (obj instanceof GraphQLRawEndpoint endpoint) {
      visitObject(endpoint.getUrl(), parser, isLegacy, variables, visited);
      visitObject(endpoint.getHeaders(), parser, isLegacy, variables, visited);
      visitObject(endpoint.getIntrospect(), parser, isLegacy, variables, visited);
    }
  }
}
