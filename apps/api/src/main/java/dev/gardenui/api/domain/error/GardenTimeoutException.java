package dev.gardenui.api.domain.error;

/** A Garden query exceeded its timeout (→ 504). */
public final class GardenTimeoutException extends DomainException {
  private static final long serialVersionUID = 1L;

  public GardenTimeoutException() {
    super("garden query timed out");
  }
}
