package dev.gardenui.api.domain.error;

/** A run is already active in this environment (→ 409). */
public final class RunConflictException extends DomainException {
  private static final long serialVersionUID = 1L;

  public RunConflictException() {
    super("a run is already active in this environment");
  }
}
