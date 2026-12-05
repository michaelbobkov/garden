package dev.gardenui.api.domain.error;

/** Base type of all domain errors; messages are safe to log but never sent verbatim to clients. */
public abstract class DomainException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  protected DomainException(String message) {
    super(message);
  }

  protected DomainException(String message, Throwable cause) {
    super(message, cause);
  }
}
