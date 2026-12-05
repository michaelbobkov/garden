package dev.gardenui.api.domain.model;

/** Garden action states (source: Garden 0.14.20 {@code actionStates}); anything else is UNKNOWN. */
public enum ActionState {
  READY("ready"),
  NOT_READY("not-ready"),
  PROCESSING("processing"),
  FAILED("failed"),
  UNKNOWN("unknown");

  private final String wireValue;

  ActionState(String wireValue) {
    this.wireValue = wireValue;
  }

  public String wireValue() {
    return wireValue;
  }

  public static ActionState fromGarden(String value) {
    for (ActionState s : values()) {
      if (s.wireValue.equals(value)) {
        return s;
      }
    }
    return UNKNOWN;
  }
}
