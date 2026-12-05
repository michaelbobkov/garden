package dev.gardenui.api.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.gardenui.api.domain.error.UnknownEnvironmentException;
import dev.gardenui.api.domain.service.ProjectService;
import dev.gardenui.api.support.StubGardenGateway;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** A-U4 · OWASP A01: only allowlisted environments that Garden knows are reachable. */
class ProjectServiceTest {

  private final StubGardenGateway gateway = new StubGardenGateway();
  private final ProjectService service =
      new ProjectService(gateway, Set.of("gcp", "local", "ghost"));

  @Test
  void projectListsIntersectionInGardenOrder() {
    var project = service.project();
    assertThat(project.name()).isEqualTo("garden-ui");
    assertThat(project.environments()).containsExactly("local", "gcp");
  }

  @Test
  void requireEnvironmentAcceptsAllowedKnownEnv() {
    assertThat(service.requireEnvironment("gcp")).isEqualTo("gcp");
  }

  @Test
  void requireEnvironmentRejectsNotAllowlisted() {
    assertThatThrownBy(() -> service.requireEnvironment("other"))
        .isInstanceOf(UnknownEnvironmentException.class);
  }

  @Test
  void requireEnvironmentRejectsAllowlistedButUnknownToGarden() {
    assertThatThrownBy(() -> service.requireEnvironment("ghost"))
        .isInstanceOf(UnknownEnvironmentException.class);
  }

  @Test
  void requireEnvironmentRejectsMalformedWithoutCallingGarden() {
    assertThatThrownBy(() -> service.requireEnvironment("a;b"))
        .isInstanceOf(UnknownEnvironmentException.class);
    assertThat(gateway.projectCalls.get()).isZero();
  }

  @Test
  void actionsAndStatusesRequireValidEnvironment() {
    assertThat(service.actions("local")).hasSize(5);
    assertThat(service.statuses("local").statuses()).hasSize(2);
    assertThatThrownBy(() -> service.actions("other"))
        .isInstanceOf(UnknownEnvironmentException.class);
    assertThat(gateway.actionCalls.get()).isEqualTo(1);
  }

  @Test
  void emptyAllowlistExposesNothing() {
    var none = new ProjectService(gateway, Set.of());
    assertThat(none.project().environments()).isEqualTo(List.of());
  }
}
