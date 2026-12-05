package dev.gardenui.api.domain.model;

import java.util.Locale;
import java.util.Optional;

/** Garden action kinds (Garden 0.14). */
public enum ActionKind {
  BUILD("Build"),
  DEPLOY("Deploy"),
  RUN("Run"),
  TEST("Test");

  private final String gardenName;

  ActionKind(String gardenName) {
    this.gardenName = gardenName;
  }

  /** Name as used by Garden and in the API contract, e.g. {@code Deploy}. */
  public String gardenName() {
    return gardenName;
  }

  /** Prefix of an action key, e.g. {@code deploy} in {@code deploy.api}. */
  public String keyPrefix() {
    return gardenName.toLowerCase(Locale.ROOT);
  }

  public String keyOf(String actionName) {
    return keyPrefix() + "." + actionName;
  }

  public static Optional<ActionKind> fromGarden(String value) {
    for (ActionKind k : values()) {
      if (k.gardenName.equals(value)) {
        return Optional.of(k);
      }
    }
    return Optional.empty();
  }
}
