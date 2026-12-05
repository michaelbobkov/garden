package dev.gardenui.api.domain.error;

/** Environment is malformed, not allowlisted or unknown to Garden (→ 404). */
public final class UnknownEnvironmentException extends DomainException {
  private static final long serialVersionUID = 1L;

  public UnknownEnvironmentException() {
    super("unknown environment");
  }
}
