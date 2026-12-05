package dev.gardenui.api.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Immutable view of a run at one point in time. */
public record RunSnapshot(
    UUID id,
    String environment,
    RunCommand command,
    List<String> actions,
    RunState state,
    String requestedBy,
    Instant createdAt,
    Instant startedAt,
    Instant finishedAt,
    Integer exitCode,
    String log,
    boolean logTruncated) {

  public RunSnapshot {
    actions = List.copyOf(actions);
  }
}
