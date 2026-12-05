package dev.gardenui.api.domain.model;

import java.util.List;
import java.util.Objects;

public record ProjectInfo(String name, List<String> environments) {
  public ProjectInfo {
    Objects.requireNonNull(name, "name");
    environments = List.copyOf(environments);
  }
}
