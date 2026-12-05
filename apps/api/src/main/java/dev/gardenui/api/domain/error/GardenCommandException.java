package dev.gardenui.api.domain.error;

/**
 * Garden reported a failure or produced unusable output (→ 502). Only the error type is kept;
 * Garden messages/stacks may contain paths.
 */
public final class GardenCommandException extends DomainException {
  private static final long serialVersionUID = 1L;

  private final String errorType;

  public GardenCommandException(String errorType, String internalMessage) {
    super("garden command failed (" + errorType + ")");
    this.errorType = errorType;
    // internalMessage is intentionally discarded: it can contain file paths and stack traces (I1).
  }

  public String errorType() {
    return errorType;
  }
}
