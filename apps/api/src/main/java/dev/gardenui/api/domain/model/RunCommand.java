package dev.gardenui.api.domain.model;

import java.util.Locale;

/** The only Garden commands the UI may run (threat T1: fixed allowlist). */
public enum RunCommand {
  BUILD(ActionKind.BUILD),
  DEPLOY(ActionKind.DEPLOY),
  TEST(ActionKind.TEST);

  private final ActionKind targetKind;

  RunCommand(ActionKind targetKind) {
    this.targetKind = targetKind;
  }

  /** Kind of the actions this command accepts. */
  public ActionKind targetKind() {
    return targetKind;
  }

  /** Garden sub-command, e.g. {@code deploy}. */
  public String cliName() {
    return name().toLowerCase(Locale.ROOT);
  }
}
