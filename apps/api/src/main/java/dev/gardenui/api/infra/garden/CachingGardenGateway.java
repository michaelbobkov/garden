package dev.gardenui.api.infra.garden;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import dev.gardenui.api.domain.model.GardenAction;
import dev.gardenui.api.domain.model.ProjectInfo;
import dev.gardenui.api.domain.model.RunCommand;
import dev.gardenui.api.domain.model.StatusSnapshot;
import dev.gardenui.api.domain.port.ExecutionResult;
import dev.gardenui.api.domain.port.GardenGateway;
import java.time.Duration;
import java.util.List;
import java.util.function.Consumer;

/**
 * TTL cache in front of the Garden CLI (threat D1). Concurrent misses for one key share a single
 * load; failures are not cached; a run invalidates the statuses of its environment.
 */
public final class CachingGardenGateway implements GardenGateway {

  /** Time-to-live per query type. */
  public record Ttls(Duration project, Duration actions, Duration status) {}

  private static final String PROJECT_KEY = "project";
  private static final int MAX_ENVIRONMENTS = 64;

  private final GardenGateway delegate;
  private final Cache<String, ProjectInfo> project;
  private final Cache<String, List<GardenAction>> actions;
  private final Cache<String, StatusSnapshot> statuses;

  public CachingGardenGateway(GardenGateway delegate, Ttls ttls, Ticker ticker) {
    this.delegate = delegate;
    this.project = cache(ttls.project(), ticker);
    this.actions = cache(ttls.actions(), ticker);
    this.statuses = cache(ttls.status(), ticker);
  }

  private static <V> Cache<String, V> cache(Duration ttl, Ticker ticker) {
    return Caffeine.newBuilder()
        .expireAfterWrite(ttl)
        .maximumSize(MAX_ENVIRONMENTS)
        .ticker(ticker)
        .build();
  }

  @Override
  public ProjectInfo project() {
    return project.get(PROJECT_KEY, k -> delegate.project());
  }

  @Override
  public List<GardenAction> actions(String environment) {
    return actions.get(environment, delegate::actions);
  }

  @Override
  public StatusSnapshot statuses(String environment) {
    return statuses.get(environment, delegate::statuses);
  }

  @Override
  public ExecutionResult execute(
      RunCommand command,
      String environment,
      List<String> actionNames,
      Consumer<String> lineSink,
      Duration timeout) {
    try {
      return delegate.execute(command, environment, actionNames, lineSink, timeout);
    } finally {
      statuses.invalidate(environment);
    }
  }
}
