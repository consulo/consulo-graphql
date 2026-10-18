package com.intellij.lang.jsgraphql.schema.builder;

import com.intellij.lang.jsgraphql.types.language.AstPrinter;
import com.intellij.lang.jsgraphql.types.language.NamedNode;
import com.intellij.lang.jsgraphql.types.language.Node;
import com.intellij.lang.jsgraphql.types.language.Type;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

public final class GraphQLRegistryBuilderUtil {
  private GraphQLRegistryBuilderUtil() {
  }

  public static <T extends NamedNode<?>> Map<String, T> mapNamedNodesByKey(List<? extends T> nodes) {
    return mapNodesByKey(nodes, NamedNode::getName);
  }

  @SuppressWarnings("rawtypes")
  public static Map<String, Type> mapTypeNodesByKey(List<Type> nodes) {
    return mapNodesByKey(nodes, AstPrinter::printAst);
  }

  public static <T extends Node<?>> Map<String, T> mapNodesByKey(List<? extends T> nodes, Function<T, String> keyMapper) {
    Map<String, T> map = new LinkedHashMap<>();
    for (T node : nodes) {
      String key = keyMapper.apply(node);
      if (key == null) continue;
      map.merge(key, node, (oldValue, newValue) -> oldValue);
    }
    return map;
  }

  public static <T extends Node<?>> void mergeNodes(Map<String, T> target, Map<String, ? extends T> source) {
    source.forEach((key, value) -> target.merge(key, value, (oldValue, newValue) -> oldValue));
  }
}
