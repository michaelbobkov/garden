package dev.gardenui.api.domain.model;

import java.util.Objects;

public record ActionStatus(String key, ActionState state) {
  public ActionStatus {
    Objects.requireNonNull(key, "key");
    Objects.requireNonNull(state, "state");
  }
}
