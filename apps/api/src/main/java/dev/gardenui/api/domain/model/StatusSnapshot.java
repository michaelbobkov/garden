package dev.gardenui.api.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** Action states of one environment as fetched from Garden at {@code fetchedAt}. */
public record StatusSnapshot(Instant fetchedAt, List<ActionStatus> statuses) {
  public StatusSnapshot {
    Objects.requireNonNull(fetchedAt, "fetchedAt");
    statuses = List.copyOf(statuses);
  }
}
