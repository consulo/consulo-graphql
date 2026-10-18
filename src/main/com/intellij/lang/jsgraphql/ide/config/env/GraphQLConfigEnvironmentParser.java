package com.intellij.lang.jsgraphql.ide.config.env;

import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigProvider;
import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ServiceAPI;
import consulo.annotation.component.ServiceImpl;
import consulo.application.util.CachedValue;
import consulo.application.util.CachedValueProvider;
import consulo.application.util.CachedValuesManager;
import consulo.document.util.TextRange;
import consulo.project.Project;
import consulo.util.lang.StringUtil;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@ServiceAPI(ComponentScope.PROJECT)
@ServiceImpl
@Singleton
public final class GraphQLConfigEnvironmentParser {
  public static GraphQLConfigEnvironmentParser getInstance(Project project) {
    return project.getInstance(GraphQLConfigEnvironmentParser.class);
  }

  private final CachedValue<ConcurrentHashMap<ConfigValue, GraphQLConfigValueNode>> cache;

  private final Pattern regex = Pattern.compile("\\$\\{([^}]*)}");

  @Inject
  public GraphQLConfigEnvironmentParser(Project project) {
    cache = CachedValuesManager.getManager(project).createCachedValue(() -> CachedValueProvider.Result.create(
      new ConcurrentHashMap<>(),
      GraphQLConfigProvider.getInstance(project)
    ));
  }

  public boolean containsVariables(@Nullable String raw, boolean isLegacy) {
    return raw != null && !parse(raw, isLegacy).getVariables().isEmpty();
  }

  public GraphQLConfigValueNode parse(String text, boolean isLegacy) {
    return cache.getValue().computeIfAbsent(new ConfigValue(text, isLegacy), it -> {
      if (it.isLegacy) {
        return parseLegacy(it.text);
      }
      else {
        return parse(it.text);
      }
    });
  }

  private GraphQLConfigValueNode parse(String text) {
    List<GraphQLConfigVariableNode> variables = new ArrayList<>();
    Matcher match = regex.matcher(text);
    while (match.find()) {
      String group = match.group(1);
      String[] parts = group != null ? group.split(":", 2) : new String[0];
      String name = parts.length > 0 ? parts[0] : null;
      String value = parts.length > 1 ? StringUtil.unquoteString(parts[1]) : null;
      variables.add(new GraphQLConfigVariableNode(name, new TextRange(match.start(), match.end()), value));
    }

    return new GraphQLConfigValueNode(text, variables);
  }

  private GraphQLConfigValueNode parseLegacy(String text) {
    List<GraphQLConfigVariableNode> variables = new ArrayList<>();
    Matcher match = regex.matcher(text);
    while (match.find()) {
      String group = match.group(1);
      String[] parts = group != null ? group.split(":", 2) : new String[0];
      String name = parts.length > 1 ? parts[1] : null;
      variables.add(new GraphQLConfigVariableNode(name, new TextRange(match.start(), match.end())));
    }

    return new GraphQLConfigValueNode(text, variables, true);
  }

  public String interpolate(String raw, boolean isLegacy, Function<String, @Nullable String> provider) {
    GraphQLConfigValueNode node = parse(raw, isLegacy);
    if (node.getVariables().isEmpty()) {
      return raw;
    }

    Matcher match = regex.matcher(node.getText());
    StringBuilder result = new StringBuilder();
    while (match.find()) {
      GraphQLConfigVariableNode variableNode = node.getRanges().get(new TextRange(match.start(), match.end()));

      String replacement = null;
      if (variableNode != null && variableNode.getName() != null) {
        replacement = provider.apply(variableNode.getName());
      }
      if (replacement == null && variableNode != null) {
        replacement = variableNode.getDefaultValue();
      }
      if (replacement == null) {
        replacement = match.group();
      }
      match.appendReplacement(result, Matcher.quoteReplacement(replacement));
    }
    match.appendTail(result);
    return result.toString();
  }

  private static final class ConfigValue {
    private final String text;
    private final boolean isLegacy;

    private ConfigValue(String text, boolean isLegacy) {
      this.text = text;
      this.isLegacy = isLegacy;
    }

    @Override
    public boolean equals(Object o) {
      if (this == o) {
        return true;
      }
      if (!(o instanceof ConfigValue that)) {
        return false;
      }
      return isLegacy == that.isLegacy && text.equals(that.text);
    }

    @Override
    public int hashCode() {
      return Objects.hash(text, isLegacy);
    }

    @Override
    public String toString() {
      return "ConfigValue(text=" + text + ", isLegacy=" + isLegacy + ")";
    }
  }

  public static final class GraphQLConfigValueNode {
    private final String text;
    private final List<GraphQLConfigVariableNode> variables;
    private final boolean isLegacy;
    private final Map<TextRange, GraphQLConfigVariableNode> ranges;

    public GraphQLConfigValueNode(String text, List<GraphQLConfigVariableNode> variables) {
      this(text, variables, false);
    }

    public GraphQLConfigValueNode(String text, List<GraphQLConfigVariableNode> variables, boolean isLegacy) {
      this.text = text;
      this.variables = variables;
      this.isLegacy = isLegacy;
      this.ranges = new LinkedHashMap<>();
      for (GraphQLConfigVariableNode variable : variables) {
        ranges.put(variable.getRange(), variable);
      }
    }

    public String getText() {
      return text;
    }

    public List<GraphQLConfigVariableNode> getVariables() {
      return variables;
    }

    public boolean isLegacy() {
      return isLegacy;
    }

    public Map<TextRange, GraphQLConfigVariableNode> getRanges() {
      return ranges;
    }

    @Override
    public boolean equals(Object o) {
      if (this == o) {
        return true;
      }
      if (!(o instanceof GraphQLConfigValueNode that)) {
        return false;
      }
      return isLegacy == that.isLegacy && text.equals(that.text) && variables.equals(that.variables);
    }

    @Override
    public int hashCode() {
      return Objects.hash(text, variables, isLegacy);
    }

    @Override
    public String toString() {
      return "GraphQLConfigValueNode(text=" + text + ", variables=" + variables + ", isLegacy=" + isLegacy + ")";
    }
  }

  public static final class GraphQLConfigVariableNode {
    private final @Nullable String name;
    private final TextRange range;
    private final @Nullable String defaultValue;

    public GraphQLConfigVariableNode(@Nullable String name, TextRange range) {
      this(name, range, null);
    }

    public GraphQLConfigVariableNode(@Nullable String name, TextRange range, @Nullable String defaultValue) {
      this.name = name;
      this.range = range;
      this.defaultValue = defaultValue;
    }

    public @Nullable String getName() {
      return name;
    }

    public TextRange getRange() {
      return range;
    }

    public @Nullable String getDefaultValue() {
      return defaultValue;
    }

    @Override
    public boolean equals(Object o) {
      if (this == o) {
        return true;
      }
      if (!(o instanceof GraphQLConfigVariableNode that)) {
        return false;
      }
      return Objects.equals(name, that.name) && range.equals(that.range) && Objects.equals(defaultValue, that.defaultValue);
    }

    @Override
    public int hashCode() {
      return Objects.hash(name, range, defaultValue);
    }

    @Override
    public String toString() {
      return "GraphQLConfigVariableNode(name=" + name + ", range=" + range + ", defaultValue=" + defaultValue + ")";
    }
  }
}
