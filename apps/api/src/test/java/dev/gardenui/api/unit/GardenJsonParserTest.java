package dev.gardenui.api.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.gardenui.api.domain.error.GardenCommandException;
import dev.gardenui.api.domain.model.ActionKind;
import dev.gardenui.api.domain.model.ActionState;
import dev.gardenui.api.domain.model.ActionStatus;
import dev.gardenui.api.infra.garden.GardenJsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** A-U1 · ADR-0002 (Garden 0.14.20 JSON), threat I1. */
class GardenJsonParserTest {

  private final GardenJsonParser parser = new GardenJsonParser();

  private static String fixture(String name) throws IOException {
    try (InputStream in = GardenJsonParserTest.class.getResourceAsStream("/garden/" + name)) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  @Test
  void parsesProject() throws IOException {
    var p = parser.parseProject(fixture("config.json"));
    assertThat(p.name()).isEqualTo("garden-ui");
    assertThat(p.environments()).containsExactly("local", "gcp", "secret-env");
  }

  @Test
  void parsesActionsAndSkipsUnknownKinds() throws IOException {
    var actions = parser.parseActions(fixture("actions.json"));
    assertThat(actions).hasSize(6);
    var deployWeb =
        actions.stream().filter(a -> a.key().equals("deploy.web")).findFirst().orElseThrow();
    assertThat(deployWeb.kind()).isEqualTo(ActionKind.DEPLOY);
    assertThat(deployWeb.name()).isEqualTo("web");
    assertThat(deployWeb.type()).isEqualTo("kubernetes");
    assertThat(deployWeb.dependencies()).containsExactly("build.web", "deploy.api");
    assertThat(actions.stream().filter(a -> a.key().equals("deploy.edge")).findFirst())
        .get()
        .extracting(a -> a.disabled())
        .isEqualTo(true);
    assertThat(actions).noneMatch(a -> a.name().equals("mystery"));
  }

  @Test
  void parsesStatusesAndMapsUnknownStates() throws IOException {
    var statuses = parser.parseStatuses(fixture("status.json"));
    assertThat(statuses)
        .contains(
            new ActionStatus("build.api", ActionState.READY),
            new ActionStatus("build.web", ActionState.NOT_READY),
            new ActionStatus("deploy.web", ActionState.PROCESSING),
            new ActionStatus("deploy.edge", ActionState.UNKNOWN),
            new ActionStatus("test.api-smoke", ActionState.FAILED));
    assertThat(statuses).hasSize(6);
  }

  @Test
  void failureEnvelopeBecomesSanitisedException() throws IOException {
    assertThatThrownBy(() -> parser.parseStatuses(fixture("error.json")))
        .isInstanceOf(GardenCommandException.class)
        .satisfies(e -> {
          var ex = (GardenCommandException) e;
          assertThat(ex.errorType()).isEqualTo("configuration");
          assertThat(ex.getMessage()).doesNotContain("/home/runner").doesNotContain("garden.mjs");
        });
  }

  @Test
  void malformedJsonBecomesGardenCommandException() {
    assertThatThrownBy(() -> parser.parseActions("not json"))
        .isInstanceOf(GardenCommandException.class);
    assertThatThrownBy(() -> parser.parseActions("{\"success\":true}"))
        .isInstanceOf(GardenCommandException.class);
  }
}
