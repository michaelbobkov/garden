package dev.gardenui.api.domain.error;

/** Too many concurrent Garden queries; caller should retry (→ 503). */
public final class GardenUnavailableException extends DomainException {
  private static final long serialVersionUID = 1L;

  public GardenUnavailableException() {
    super("garden is busy");
  }
}
