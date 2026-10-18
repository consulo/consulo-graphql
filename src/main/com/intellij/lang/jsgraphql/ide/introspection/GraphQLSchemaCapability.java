package com.intellij.lang.jsgraphql.ide.introspection;

public enum GraphQLSchemaCapability {
  /**
   * For example, the following GraphQL schema:
   *
   * <pre>{@code
   * input InputType {
   *     someInputField: String @deprecated
   * }
   * }</pre>
   *
   * The introspection schema is defined like this:
   * <pre>{@code
   * type __Type {
   *     inputFields(includeDeprecated: Boolean = false): [__InputValue!]
   * }
   * }</pre>
   */
  INCLUDE_DEPRECATED_INPUT_FIELDS,

  /**
   * For example, the following GraphQL schema:
   *
   * <pre>{@code
   * type Query {
   *     someField(someArg: Int @deprecated) : String
   * }
   * }</pre>
   *
   * The introspection schema is defined like this:
   * <pre>{@code
   * type __Field {
   *     args(includeDeprecated: Boolean = false): [__InputValue!]!
   * }
   * }</pre>
   */
  INCLUDE_DEPRECATED_FIELD_ARGS,

  /**
   * The introspection schema is defined like this:
   * <pre>{@code
   * type __Directive {
   *   args(includeDeprecated: Boolean = false): [__InputValue!]!
   * }
   * }</pre>
   */
  INCLUDE_DEPRECATED_DIRECTIVE_ARGS,

  /**
   * The introspection schema is defined like this:
   * <pre>{@code
   * type __InputValue {
   *   isDeprecated: Boolean!
   * }
   * }</pre>
   */
  INPUT_VALUE_IS_DEPRECATED,

  /**
   * The introspection schema is defined like this:
   * <pre>{@code
   * type __InputValue {
   *   deprecationReason: String
   * }
   * }</pre>
   */
  INPUT_VALUE_DEPRECATION_REASON,

  /**
   * The introspection schema is defined like this:
   * <pre>{@code
   * type __InputValue {
   *   defaultValue: String
   * }
   * }</pre>
   */
  INPUT_VALUE_DEFAULT_VALUE,

  /**
   * Allows adding {@code repeatable} modifier to directive definitions.
   *
   * For example, the following GraphQL schema:
   *
   * <pre>{@code
   * directive @some_directive repeatable on FIELD
   * }</pre>
   *
   * The introspection schema is defined like this:
   * <pre>{@code
   * type __Directive {
   *   isRepeatable: Boolean!
   * }
   * }</pre>
   */
  DIRECTIVE_IS_REPEATABLE,

  /**
   * Allows specifying a URL that provides the specification for a scalar type.
   *
   * For example, the following GraphQL schema:
   *
   * <pre>{@code
   * scalar DateTime @specifiedBy(url: "https://scalars.graphql.org/andimarek/date-time")
   * }</pre>
   *
   * The introspection schema is defined like this:
   * <pre>{@code
   * type __Type {
   *   specifiedByURL: String
   * }
   * }</pre>
   */
  SPECIFIED_BY_URL,
}
