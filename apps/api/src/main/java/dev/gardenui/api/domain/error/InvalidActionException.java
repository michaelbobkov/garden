package dev.gardenui.api.domain.error;

/** Action names are invalid or do not match the command's action kind (→ 422 / 400). */
public final class InvalidActionException extends DomainException {
  private static final long serialVersionUID = 1L;

  public InvalidActionException(String message) {
    super(message);
  }
}
