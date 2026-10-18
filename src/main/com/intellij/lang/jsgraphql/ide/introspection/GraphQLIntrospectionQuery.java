package com.intellij.lang.jsgraphql.ide.introspection;

import java.util.EnumSet;

import static com.intellij.lang.jsgraphql.ide.introspection.GraphQLSchemaCapability.DIRECTIVE_IS_REPEATABLE;
import static com.intellij.lang.jsgraphql.ide.introspection.GraphQLSchemaCapability.INCLUDE_DEPRECATED_DIRECTIVE_ARGS;
import static com.intellij.lang.jsgraphql.ide.introspection.GraphQLSchemaCapability.INCLUDE_DEPRECATED_FIELD_ARGS;
import static com.intellij.lang.jsgraphql.ide.introspection.GraphQLSchemaCapability.INCLUDE_DEPRECATED_INPUT_FIELDS;
import static com.intellij.lang.jsgraphql.ide.introspection.GraphQLSchemaCapability.INPUT_VALUE_DEFAULT_VALUE;
import static com.intellij.lang.jsgraphql.ide.introspection.GraphQLSchemaCapability.INPUT_VALUE_DEPRECATION_REASON;
import static com.intellij.lang.jsgraphql.ide.introspection.GraphQLSchemaCapability.INPUT_VALUE_IS_DEPRECATED;
import static com.intellij.lang.jsgraphql.ide.introspection.GraphQLSchemaCapability.SPECIFIED_BY_URL;

public final class GraphQLIntrospectionQuery {
  private static final String INCLUDE_DEPRECATED_PARAMS = "(includeDeprecated: true)";

  private GraphQLIntrospectionQuery() {
  }

  private static String includeDeprecated(EnumSet<GraphQLSchemaCapability> capabilities, GraphQLSchemaCapability desiredCapability) {
    return includeIf(capabilities, desiredCapability, INCLUDE_DEPRECATED_PARAMS);
  }

  private static String includeIf(EnumSet<GraphQLSchemaCapability> capabilities, GraphQLSchemaCapability desiredCapability, String text) {
    return capabilities.contains(desiredCapability) ? text : "";
  }

  public static String buildIntrospectionQueryFromTemplate(EnumSet<GraphQLSchemaCapability> capabilities) {
    return """
      query IntrospectionQuery {
        __schema {
          queryType { name }
          mutationType { name }
          subscriptionType { name }
          types {
            ...FullType
          }
          directives {
            name
            description
            locations
            args%s {
              ...InputValue
            }
            %s
          }
        }
      }

      fragment FullType on __Type {
        kind
        name
        description
        fields(includeDeprecated: true) {
          name
          description
          args%s {
            ...InputValue
          }
          type {
            ...TypeRef
          }
          isDeprecated
          deprecationReason
        }
        inputFields%s {
          ...InputValue
        }
        interfaces {
          ...TypeRef
        }
        enumValues(includeDeprecated: true) {
          name
          description
          isDeprecated
          deprecationReason
        }
        possibleTypes {
          ...TypeRef
        }
        %s
      }

      fragment InputValue on __InputValue {
        name
        description
        type { ...TypeRef }
        %s
        %s
        %s
      }

      fragment TypeRef on __Type {
        kind
        name
        ofType {
          kind
          name
          ofType {
            kind
            name
            ofType {
              kind
              name
              ofType {
                kind
                name
                ofType {
                  kind
                  name
                  ofType {
                    kind
                    name
                    ofType {
                      kind
                      name
                    }
                  }
                }
              }
            }
          }
        }
      }""".formatted(
      includeDeprecated(capabilities, INCLUDE_DEPRECATED_DIRECTIVE_ARGS),
      includeIf(capabilities, DIRECTIVE_IS_REPEATABLE, "isRepeatable"),
      includeDeprecated(capabilities, INCLUDE_DEPRECATED_FIELD_ARGS),
      includeDeprecated(capabilities, INCLUDE_DEPRECATED_INPUT_FIELDS),
      includeIf(capabilities, SPECIFIED_BY_URL, "specifiedByURL"),
      includeIf(capabilities, INPUT_VALUE_DEFAULT_VALUE, "defaultValue"),
      includeIf(capabilities, INPUT_VALUE_IS_DEPRECATED, "isDeprecated"),
      includeIf(capabilities, INPUT_VALUE_DEPRECATION_REASON, "deprecationReason")
    );
  }

  /**
   * Introspection query that returns the structure of the __Type, __Field, __Directive, and __InputValue fields.
   * See {@code GraphQLIntrospectionQueryExecutor.parseSchemaCapabilities}.
   * <p>
   * The following capabilities are located:
   *
   * <pre>
   * Capability                          | Introspection query path
   * ------------------------------------|---------------------------------------
   * {@link GraphQLSchemaCapability#INCLUDE_DEPRECATED_INPUT_FIELDS}   | __Type &gt; fields[] &gt; "name": "inputFields" &gt; args[] &gt; "name": "includeDeprecated"
   * {@link GraphQLSchemaCapability#INCLUDE_DEPRECATED_FIELD_ARGS}     | __Field &gt; fields[] &gt; "name": "args" &gt; args[] &gt; "name": "includeDeprecated"
   * {@link GraphQLSchemaCapability#INCLUDE_DEPRECATED_DIRECTIVE_ARGS} | __Directive &gt; fields[] &gt; "name": "args" &gt; args[] &gt; "name": "includeDeprecated"
   * {@link GraphQLSchemaCapability#INPUT_VALUE_IS_DEPRECATED}         | __InputValue &gt; fields[] &gt; "name": "isDeprecated"
   * {@link GraphQLSchemaCapability#INPUT_VALUE_DEPRECATION_REASON}    | __InputValue &gt; fields[] &gt; "name": "deprecationReason"
   * {@link GraphQLSchemaCapability#INPUT_VALUE_DEFAULT_VALUE}         | __InputValue &gt; fields[] &gt; "name": "defaultValue"
   * {@link GraphQLSchemaCapability#DIRECTIVE_IS_REPEATABLE}           |  __Directive &gt; fields[] &gt; "name": "isRepeatable"
   * {@link GraphQLSchemaCapability#SPECIFIED_BY_URL}                  | __Type &gt; fields[] &gt; "name": "specifiedByURL"
   * </pre>
   */
  public static final String INTROSPECTION_SCHEMA_CAPABILITIES_QUERY = """
    query IntrospectionCapabilitiesQuery {
      __schema {
        types {
          name
          fields {
            name
            args {
              name
            }
          }
        }
      }
    }""";
}
