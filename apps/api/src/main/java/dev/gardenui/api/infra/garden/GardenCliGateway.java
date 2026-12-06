package dev.gardenui.api.infra.garden;

import dev.gardenui.api.domain.error.GardenCommandException;
import dev.gardenui.api.domain.error.GardenTimeoutException;
import dev.gardenui.api.domain.model.GardenAction;
import dev.gardenui.api.domain.model.ProjectInfo;
import dev.gardenui.api.domain.model.RunCommand;
import dev.gardenui.api.domain.model.StatusSnapshot;
import dev.gardenui.api.domain.port.ExecutionResult;
import dev.gardenui.api.domain.port.GardenGateway;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/** GardenGateway backed by the Garden CLI with {@code --output json} (ADR-0002). */
public final class GardenCliGateway implements GardenGateway {

  /** Adapter settings (from validated configuration). */
  public record Settings(
      String binary, Path projectRoot, Duration queryTimeout, long maxOutputBytes) {}

  private final ProcessRunner runner;
  private final GardenJsonParser parser;
  private final Settings settings;
  private final QueryLimiter limiter;
  private final GardenHomes homes;
  private final Clock clock;

  public GardenCliGateway(
      ProcessRunner runner,
      GardenJsonParser parser,
      Settings settings,
      QueryLimiter limiter,
      GardenHomes homes,
      Clock clock) {
    this.runner = runner;
    this.parser = parser;
    this.settings = settings;
    this.limiter = limiter;
    this.homes = homes;
    this.clock = clock;
  }

  @Override
  public ProjectInfo project() {
    return query(parser::parseProject, "get", "config", "--resolve", "partial");
  }

  @Override
  public List<GardenAction> actions(String environment) {
    return query(parser::parseActions, "get", "actions", "--detail", "--env", environment);
  }

  @Override
  public StatusSnapshot statuses(String environment) {
    var statuses =
        query(parser::parseStatuses, "get", "status", "--skip-detail", "--env", environment);
    return new StatusSnapshot(clock.instant(), statuses);
  }

  @Override
  public ExecutionResult execute(
      RunCommand command,
      String environment,
      List<String> actionNames,
      Consumer<String> lineSink,
      Duration timeout) {
    List<String> argv = new ArrayList<>();
    argv.add(settings.binary());
    argv.add(command.cliName());
    argv.addAll(actionNames);
    argv.addAll(
        List.of(
            "--env",
            environment,
            "--root",
            settings.projectRoot().toString(),
            "--yes",
            "--show-timestamps",
            "--log-level",
            "info"));
    try (var home = homes.lease()) {
      var result =
          runner.stream(argv, settings.projectRoot(), timeout, lineSink, home.environment());
      return new ExecutionResult(result.exitCode(), result.timedOut());
    }
  }

  private <T> T query(Function<String, T> parse, String... args) {
    List<String> argv = new ArrayList<>();
    argv.add(settings.binary());
    argv.addAll(List.of(args));
    argv.addAll(List.of("--root", settings.projectRoot().toString(), "-o", "json"));
    return limiter.call(() -> {
      ProcessRunner.Result r;
      try (var home = homes.lease()) {
        r =
            runner.run(
                argv,
                settings.projectRoot(),
                settings.queryTimeout(),
                settings.maxOutputBytes(),
                home.environment());
      }
      if (r.timedOut()) {
        throw new GardenTimeoutException();
      }
      if (r.stdout().isBlank()) {
        throw new GardenCommandException("no-output", null);
      }
      // Non-zero exit codes still carry a JSON error envelope that the parser turns into an error.
      return parse.apply(r.stdout());
    });
  }
}
