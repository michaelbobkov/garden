package dev.gardenui.api.domain.validation;

import dev.gardenui.api.domain.error.InvalidActionException;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Allowlist validation for values that end up in the Garden CLI argv (threat T1). Names cannot
 * start with '-' so they can never be parsed as flags.
 */
public final class ActionNames {

  /** Maximum number of actions in one run request. */
  public static final int MAX_ACTIONS_PER_RUN = 20;

  private static final Pattern ACTION = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._-]{0,62}$");
  private static final Pattern ENVIRONMENT = Pattern.compile("^[a-z0-9][a-z0-9-]{0,62}$");

  private ActionNames() {}

  public static boolean isValid(String name) {
    return name != null && ACTION.matcher(name).matches();
  }

  public static boolean isValidEnvironment(String env) {
    return env != null && ENVIRONMENT.matcher(env).matches();
  }

  public static void requireValid(List<String> names) {
    if (names == null || names.isEmpty() || names.size() > MAX_ACTIONS_PER_RUN) {
      throw new InvalidActionException(
          "between 1 and " + MAX_ACTIONS_PER_RUN + " actions required");
    }
    for (String n : names) {
      if (!isValid(n)) {
        throw new InvalidActionException("invalid action name");
      }
    }
  }
}
