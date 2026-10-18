package com.intellij.lang.jsgraphql.schema.library;

import consulo.localize.LocalizeValue;
import consulo.project.Project;
import org.jspecify.annotations.Nullable;

public abstract class GraphQLLibraryDescriptor {
  private final String identifier;
  private final LocalizeValue displayName;
  private final LocalizeValue description;
  private final GraphQLLibraryAttachmentScope attachmentScope;

  public GraphQLLibraryDescriptor(String identifier) {
    this(identifier, LocalizeValue.of(identifier));
  }

  public GraphQLLibraryDescriptor(String identifier, LocalizeValue displayName) {
    this(identifier, displayName, LocalizeValue.empty());
  }

  public GraphQLLibraryDescriptor(String identifier, LocalizeValue displayName, LocalizeValue description) {
    this(identifier, displayName, description, GraphQLLibraryAttachmentScope.GLOBAL);
  }

  public GraphQLLibraryDescriptor(String identifier,
                                  LocalizeValue displayName,
                                  LocalizeValue description,
                                  GraphQLLibraryAttachmentScope attachmentScope) {
    this.identifier = identifier;
    this.displayName = displayName;
    this.description = description;
    this.attachmentScope = attachmentScope;
  }

  public String getIdentifier() {
    return identifier;
  }

  public LocalizeValue getDisplayName() {
    return displayName;
  }

  public LocalizeValue getDescription() {
    return description;
  }

  public GraphQLLibraryAttachmentScope getAttachmentScope() {
    return attachmentScope;
  }

  public abstract boolean isEnabled(Project project);

  @Override
  public boolean equals(@Nullable Object other) {
    if (this == other) return true;
    if (other == null || getClass() != other.getClass()) return false;

    GraphQLLibraryDescriptor that = (GraphQLLibraryDescriptor)other;

    if (!identifier.equals(that.identifier)) return false;
    if (!displayName.equals(that.displayName)) return false;
    if (!description.equals(that.description)) return false;
    if (attachmentScope != that.attachmentScope) return false;

    return true;
  }

  @Override
  public int hashCode() {
    int result = identifier.hashCode();
    result = 31 * result + displayName.hashCode();
    result = 31 * result + description.hashCode();
    result = 31 * result + attachmentScope.hashCode();
    return result;
  }
}
