package dev.gardenui.api.domain.error;

/** The global concurrent run limit is reached (→ 429). */
public final class RunCapacityException extends DomainException {
  private static final long serialVersionUID = 1L;

  public RunCapacityException() {
    super("too many concurrent runs");
  }
}
