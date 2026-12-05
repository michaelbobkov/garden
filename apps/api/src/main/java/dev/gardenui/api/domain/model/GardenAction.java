package dev.gardenui.api.domain.model;

import java.util.List;
import java.util.Objects;

/** One Garden action and its edges in the dependency graph. */
public record GardenAction(
    String key,
    ActionKind kind,
    String name,
    String type,
    boolean disabled,
    List<String> dependencies,
    List<String> dependents) {

  public GardenAction {
    Objects.requireNonNull(key, "key");
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(name, "name");
    type = type == null ? "" : type;
    dependencies = dependencies == null ? List.of() : List.copyOf(dependencies);
    dependents = dependents == null ? List.of() : List.copyOf(dependents);
  }
}
