package dev.gardenui.api.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import dev.gardenui.api.domain.model.ActionStatus;
import dev.gardenui.api.domain.model.GardenAction;
import dev.gardenui.api.domain.model.RunCommand;
import dev.gardenui.api.domain.model.RunSnapshot;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Explicit request/response DTOs mirroring contracts/openapi.yaml (no entity binding, API3/T2). */
public final class Dtos {

  private Dtos() {}

  public record MeResponse(String principal, List<String> roles) {}

  public record ProjectResponse(String name, List<String> environments) {}

  public record ActionResponse(
      String key,
      String kind,
      String name,
      String type,
      boolean disabled,
      List<String> dependencies,
      List<String> dependents) {
    static ActionResponse of(GardenAction a) {
      return new ActionResponse(
          a.key(),
          a.kind().gardenName(),
          a.name(),
          a.type(),
          a.disabled(),
          a.dependencies(),
          a.dependents());
    }
  }

  public record ActionListResponse(String environment, List<ActionResponse> actions) {}

  public record StatusResponse(String key, String state) {
    static StatusResponse of(ActionStatus s) {
      return new StatusResponse(s.key(), s.state().wireValue());
    }
  }

  public record StatusListResponse(
      String environment, Instant fetchedAt, List<StatusResponse> statuses) {}

  /** Wire names of run commands; unknown values are rejected by Jackson (→ 400). */
  public enum RunCommandDto {
    @JsonProperty("build")
    BUILD(RunCommand.BUILD),
    @JsonProperty("deploy")
    DEPLOY(RunCommand.DEPLOY),
    @JsonProperty("test")
    TEST(RunCommand.TEST);

    private final RunCommand command;

    RunCommandDto(RunCommand command) {
      this.command = command;
    }

    public RunCommand command() {
      return command;
    }
  }

  public record RunRequest(
      @NotNull RunCommandDto command,
      @NotNull @Size(min = 1, max = 20)
          List<@NotNull @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9._-]{0,62}$") String> actions) {}

  public record RunSummaryResponse(
      UUID id,
      String environment,
      String command,
      List<String> actions,
      String state,
      String requestedBy,
      Instant createdAt,
      Instant startedAt,
      Instant finishedAt,
      Integer exitCode) {
    static RunSummaryResponse of(RunSnapshot r) {
      return new RunSummaryResponse(
          r.id(),
          r.environment(),
          r.command().cliName(),
          r.actions(),
          wireState(r),
          r.requestedBy(),
          r.createdAt(),
          r.startedAt(),
          r.finishedAt(),
          r.exitCode());
    }
  }

  public record RunResponse(
      UUID id,
      String environment,
      String command,
      List<String> actions,
      String state,
      String requestedBy,
      Instant createdAt,
      Instant startedAt,
      Instant finishedAt,
      Integer exitCode,
      String log,
      boolean logTruncated) {
    static RunResponse of(RunSnapshot r) {
      return new RunResponse(
          r.id(),
          r.environment(),
          r.command().cliName(),
          r.actions(),
          wireState(r),
          r.requestedBy(),
          r.createdAt(),
          r.startedAt(),
          r.finishedAt(),
          r.exitCode(),
          r.log(),
          r.logTruncated());
    }
  }

  public record RunListResponse(List<RunSummaryResponse> runs) {}

  private static String wireState(RunSnapshot r) {
    return r.state().name().toLowerCase(Locale.ROOT);
  }
}
