package com.intellij.lang.jsgraphql.ide.config.serialization;

import com.intellij.lang.jsgraphql.GraphQLUtil;
import com.intellij.lang.jsgraphql.ide.config.loader.GraphQLConfigKeys;
import com.intellij.lang.jsgraphql.ide.config.loader.GraphQLRawConfig;
import com.intellij.lang.jsgraphql.ide.config.loader.GraphQLRawProjectConfig;
import com.intellij.lang.jsgraphql.ide.config.loader.GraphQLRawSchemaPointer;
import consulo.logging.Logger;
import org.jspecify.annotations.Nullable;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.Tag;
import org.yaml.snakeyaml.representer.Represent;
import org.yaml.snakeyaml.representer.Representer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class GraphQLConfigPrinter {
  private static final Logger LOG = Logger.getInstance(GraphQLConfigPrinter.class);

  private GraphQLConfigPrinter() {
  }

  public static @Nullable String toYml(GraphQLRawConfig config) {
    try {
      DumperOptions options = new DumperOptions();
      options.setIndent(2);
      options.setPrettyFlow(true);
      options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
      Yaml yaml = new Yaml(new ConfigRepresenter(), options);
      return yaml.dump(config);
    }
    catch (Exception e) {
      LOG.warn(e);
      return null;
    }
  }

  private static final class ConfigRepresenter extends Representer {
    private ConfigRepresenter() {
      super(new DumperOptions());

      nullRepresenter = new RepresentNull();

      multiRepresenters.put(List.class, new RepresentConfigList());
      multiRepresenters.put(Map.class, new RepresentConfigMap());

      representers.put(GraphQLRawConfig.class, new RepresentConfig());
      representers.put(GraphQLRawProjectConfig.class, new RepresentProjectConfig());
      representers.put(GraphQLRawSchemaPointer.class, new RepresentSchemaPointer());
    }

    private final class RepresentConfig implements Represent {
      @Override
      public Node representData(Object data) {
        GraphQLRawConfig config = (GraphQLRawConfig)data;
        Map<String, @Nullable Object> map = new LinkedHashMap<>();

        map.put(GraphQLConfigKeys.SCHEMA, config.getSchema());
        map.put(GraphQLConfigKeys.DOCUMENTS, config.getDocuments());
        map.put(GraphQLConfigKeys.INCLUDE, config.getInclude());
        map.put(GraphQLConfigKeys.EXCLUDE, config.getExclude());
        map.put(GraphQLConfigKeys.PROJECTS, config.getProjects());
        map.put(GraphQLConfigKeys.EXTENSIONS, config.getExtensions());

        return ConfigRepresenter.this.representData(map);
      }
    }

    private final class RepresentProjectConfig implements Represent {
      @Override
      public Node representData(Object data) {
        GraphQLRawProjectConfig config = (GraphQLRawProjectConfig)data;
        Map<String, @Nullable Object> map = new LinkedHashMap<>();

        map.put(GraphQLConfigKeys.SCHEMA, config.getSchema());
        map.put(GraphQLConfigKeys.DOCUMENTS, config.getDocuments());
        map.put(GraphQLConfigKeys.INCLUDE, config.getInclude());
        map.put(GraphQLConfigKeys.EXCLUDE, config.getExclude());
        map.put(GraphQLConfigKeys.EXTENSIONS, config.getExtensions());

        return ConfigRepresenter.this.representData(map);
      }
    }

    private final class RepresentSchemaPointer implements Represent {
      @Override
      public Node representData(Object data) {
        GraphQLRawSchemaPointer schemaPointer = (GraphQLRawSchemaPointer)data;
        if (schemaPointer.getHeaders().isEmpty()) {
          return representScalar(Tag.STR, schemaPointer.getPattern());
        }
        else {
          Map<String, @Nullable Object> params = new LinkedHashMap<>();
          params.put(GraphQLConfigKeys.HEADERS, schemaPointer.getHeaders());
          params.put(GraphQLConfigKeys.INTROSPECT, schemaPointer.getIntrospect());
          return representMapping(
            Tag.MAP,
            Map.of(schemaPointer.getPattern(), params),
            DumperOptions.FlowStyle.BLOCK
          );
        }
      }
    }

    private final class RepresentConfigList implements Represent {
      @Override
      public Node representData(Object data) {
        List<?> source = GraphQLUtil.asSafely(data, List.class);
        List<Object> list = new ArrayList<>();
        if (source != null) {
          for (Object item : source) {
            if (item != null) {
              list.add(item);
            }
          }
        }
        if (list.isEmpty()) {
          return ConfigRepresenter.this.representData(null);
        }
        else if (list.size() == 1) {
          Object singleItem = list.get(0);
          if (singleItem instanceof GraphQLRawSchemaPointer pointer && !pointer.getHeaders().isEmpty()) {
            return representSequence(
              getTag(data.getClass(), Tag.SEQ),
              list,
              DumperOptions.FlowStyle.AUTO
            );
          }
          else {
            return ConfigRepresenter.this.representData(singleItem);
          }
        }
        else {
          return representSequence(
            getTag(data.getClass(), Tag.SEQ),
            list,
            DumperOptions.FlowStyle.AUTO
          );
        }
      }
    }

    private final class RepresentConfigMap implements Represent {
      @Override
      public Node representData(Object data) {
        Map<?, ?> map = (Map<?, ?>)data;
        Map<Object, Object> filtered = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
          Object value = entry.getValue();
          boolean keep;
          if (value == null) {
            keep = false;
          }
          else if (value instanceof Collection<?> collection) {
            keep = !collection.isEmpty();
          }
          else {
            keep = true;
          }
          if (keep) {
            filtered.put(entry.getKey(), value);
          }
        }
        if (filtered.isEmpty()) {
          return ConfigRepresenter.this.representData(null);
        }

        return representMapping(
          getTag(data.getClass(), Tag.MAP),
          filtered,
          DumperOptions.FlowStyle.AUTO
        );
      }
    }

    private final class RepresentNull implements Represent {
      @Override
      public Node representData(@Nullable Object data) {
        return representScalar(Tag.NULL, "");
      }
    }
  }
}
