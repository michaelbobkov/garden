package dev.gardenui.api.domain.error;

/** No such run (→ 404). */
public final class RunNotFoundException extends DomainException {
  private static final long serialVersionUID = 1L;

  public RunNotFoundException() {
    super("run not found");
  }
}
