package dev.gardenui.api.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.gardenui.api.domain.error.GardenCommandException;
import dev.gardenui.api.domain.model.ActionState;
import dev.gardenui.api.domain.model.RunCommand;
import dev.gardenui.api.infra.garden.GardenCliGateway;
import dev.gardenui.api.infra.garden.GardenHomes;
import dev.gardenui.api.infra.garden.GardenJsonParser;
import dev.gardenui.api.infra.garden.ProcessRunner;
import dev.gardenui.api.infra.garden.QueryLimiter;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/** A-I2 · ADR-0002: the adapter builds the documented argv and parses real Garden JSON. */
@DisabledOnOs(OS.WINDOWS)
class GardenCliGatewayIT {

  private Path fake;
  private Path projectRoot;

  @BeforeEach
  void setUp() throws URISyntaxException {
    fake = Path.of(GardenCliGatewayIT.class.getResource("/garden/fake-garden.sh").toURI());
    fake.toFile().setExecutable(true);
    projectRoot = Path.of(GardenCliGatewayIT.class.getResource("/garden/project").toURI());
  }

  @TempDir Path sharedHome;

  private GardenCliGateway gateway(Map<String, String> env) {
    var base = new java.util.HashMap<>(env);
    base.put("PATH", "/usr/local/bin:/usr/bin:/bin");
    return new GardenCliGateway(
        new ProcessRunner(base),
        new GardenJsonParser(),
        new GardenCliGateway.Settings(
            fake.toString(), projectRoot, Duration.ofSeconds(10), 1_000_000),
        new QueryLimiter(2, Duration.ofSeconds(1)),
        new GardenHomes(sharedHome),
        Clock.systemUTC());
  }

  @Test
  void everyInvocationRunsWithItsOwnTemporaryHome() throws Exception {
    Path log = sharedHome.resolve("homes.log");
    var g = gateway(Map.of("GARDEN_UI_FAKE_HOME_LOG", log.toString()));
    g.project();
    g.execute(RunCommand.DEPLOY, "local", List.of("api"), line -> {}, Duration.ofSeconds(10));
    List<String> homes = java.nio.file.Files.readAllLines(log);
    assertThat(homes).hasSize(2).doesNotHaveDuplicates();
    assertThat(homes)
        .allSatisfy(h -> assertThat(Path.of(h)).startsWithRaw(sharedHome).doesNotExist());
  }

  @Test
  void queriesProjectActionsAndStatuses() {
    var g = gateway(Map.of());
    assertThat(g.project().name()).isEqualTo("garden-ui");
    assertThat(g.actions("local")).hasSize(6);
    var status = g.statuses("local");
    assertThat(status.fetchedAt()).isNotNull();
    assertThat(status.statuses())
        .anyMatch(s -> s.key().equals("deploy.api") && s.state() == ActionState.READY);
  }

  @Test
  void gardenErrorBecomesGardenCommandException() {
    var g = gateway(Map.of("GARDEN_UI_FAKE_MODE", "error"));
    assertThatThrownBy(() -> g.statuses("local")).isInstanceOf(GardenCommandException.class);
  }

  @Test
  void executeStreamsLinesWithYesFlag() {
    var g = gateway(Map.of());
    List<String> lines = new ArrayList<>();
    var r =
        g.execute(
            RunCommand.DEPLOY, "local", List.of("api", "web"), lines::add, Duration.ofSeconds(10));
    assertThat(r.exitCode()).isZero();
    assertThat(lines).anyMatch(l -> l.contains("starting deploy")).contains("done");
  }

  @Test
  void executeReportsFailureExitCode() {
    var g = gateway(Map.of());
    var r =
        g.execute(
            RunCommand.TEST, "local", List.of("failing-test"), l -> {}, Duration.ofSeconds(10));
    assertThat(r.exitCode()).isEqualTo(1);
  }
}
