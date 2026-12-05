package dev.gardenui.api.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.gardenui.api.domain.error.InvalidActionException;
import dev.gardenui.api.domain.validation.ActionNames;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** A-U2 · threat T1 (command injection). */
class ActionNamesTest {

  @ParameterizedTest
  @ValueSource(strings = {"api", "api-smoke", "web_1", "a.b", "A1", "x"})
  void acceptsGardenStyleNames(String name) {
    assertThat(ActionNames.isValid(name)).isTrue();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "",
        "-rf",
        "--env=prod",
        "a;rm -rf /",
        "$(touch pwned)",
        "`id`",
        "a b",
        "a|b",
        "a&b",
        "../etc",
        ".hidden",
        "name\nnext",
        "ünicode",
        "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
      })
  void rejectsInjectionAndMalformedNames(String name) {
    assertThat(ActionNames.isValid(name)).isFalse();
  }

  @ParameterizedTest
  @ValueSource(strings = {"local", "gcp", "dev-1", "a"})
  void acceptsEnvironmentNames(String env) {
    assertThat(ActionNames.isValidEnvironment(env)).isTrue();
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "GCP", "-x", "a b", "a;b", "local.ns"})
  void rejectsBadEnvironmentNames(String env) {
    assertThat(ActionNames.isValidEnvironment(env)).isFalse();
  }

  @org.junit.jupiter.api.Test
  void requireValidThrowsOnFirstBadName() {
    assertThatThrownBy(() -> ActionNames.requireValid(List.of("ok", "--yes")))
        .isInstanceOf(InvalidActionException.class);
  }
}
