package dev.gardenui.api.domain.service;

import dev.gardenui.api.domain.error.InvalidActionException;
import dev.gardenui.api.domain.error.RunCapacityException;
import dev.gardenui.api.domain.error.RunConflictException;
import dev.gardenui.api.domain.model.GardenAction;
import dev.gardenui.api.domain.model.RunCommand;
import dev.gardenui.api.domain.model.RunSnapshot;
import dev.gardenui.api.domain.model.RunState;
import dev.gardenui.api.domain.port.AuditEvent;
import dev.gardenui.api.domain.port.AuditLog;
import dev.gardenui.api.domain.port.ExecutionResult;
import dev.gardenui.api.domain.port.GardenGateway;
import dev.gardenui.api.domain.validation.ActionNames;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.stream.Collectors;

/**
 * Write side: validates and executes Garden runs asynchronously with business limits (threat D2):
 * one active run per environment, a global cap, a timeout, a bounded log and bounded history.
 */
public final class RunService {

  /** Limits from configuration. */
  public record Limits(int maxConcurrent, int historySize, int maxLogChars, Duration timeout) {}

  private final GardenGateway gateway;
  private final ProjectService projects;
  private final AuditLog audit;
  private final Executor executor;
  private final Clock clock;
  private final Limits limits;

  private final Object lock = new Object();
  private final Map<UUID, RunRecord> runs = new HashMap<>();
  private final Deque<UUID> order = new ArrayDeque<>();
  private final Set<String> activeEnvironments = new HashSet<>();

  public RunService(
      GardenGateway gateway,
      ProjectService projects,
      AuditLog audit,
      Executor executor,
      Clock clock,
      Limits limits) {
    this.gateway = gateway;
    this.projects = projects;
    this.audit = audit;
    this.executor = executor;
    this.clock = clock;
    this.limits = limits;
  }

  public RunSnapshot start(
      String environment, RunCommand command, List<String> actionNames, String principal) {
    String env = projects.requireEnvironment(environment);
    ActionNames.requireValid(actionNames);
    List<String> names = List.copyOf(new LinkedHashSet<>(actionNames));
    Set<String> runnable =
        projects.actions(env).stream()
            .filter(a -> a.kind() == command.targetKind() && !a.disabled())
            .map(GardenAction::name)
            .collect(Collectors.toSet());
    if (!runnable.containsAll(names)) {
      throw new InvalidActionException(
          "actions must be enabled " + command.targetKind().gardenName() + " actions");
    }

    RunRecord run;
    synchronized (lock) {
      if (activeEnvironments.contains(env)) {
        throw new RunConflictException();
      }
      if (activeEnvironments.size() >= limits.maxConcurrent()) {
        throw new RunCapacityException();
      }
      run =
          new RunRecord(
              UUID.randomUUID(),
              env,
              command,
              names,
              principal,
              clock.instant(),
              limits.maxLogChars());
      activeEnvironments.add(env);
      runs.put(run.id, run);
      order.addFirst(run.id);
      evictHistory();
    }
    audit.record(
        new AuditEvent("run.requested", principal, env, command, names, run.id, "accepted"));
    RunSnapshot accepted = run.snapshot();
    try {
      executor.execute(() -> execute(run));
    } catch (RuntimeException rejected) {
      finish(run, RunState.FAILED, null);
      throw rejected;
    }
    return accepted;
  }

  public Optional<RunSnapshot> find(UUID id) {
    synchronized (lock) {
      return Optional.ofNullable(runs.get(id)).map(RunRecord::snapshot);
    }
  }

  /** Newest first. */
  public List<RunSnapshot> recent(int limit) {
    synchronized (lock) {
      return order.stream()
          .limit(Math.max(0, limit))
          .map(runs::get)
          .map(RunRecord::snapshot)
          .toList();
    }
  }

  private void execute(RunRecord run) {
    run.markRunning(clock.instant());
    RunState state;
    Integer exitCode = null;
    try {
      ExecutionResult result =
          gateway.execute(
              run.command, run.environment, run.actions, run.log::append, limits.timeout());
      exitCode = result.timedOut() ? null : result.exitCode();
      state =
          result.timedOut()
              ? RunState.TIMED_OUT
              : result.exitCode() == 0 ? RunState.SUCCEEDED : RunState.FAILED;
      if (result.timedOut()) {
        run.log.append(
            "[garden-ui] run exceeded the timeout of " + limits.timeout() + " and was stopped");
      }
    } catch (RuntimeException e) {
      // Details may contain paths/credentials; they go to the server log only (via caller), not to
      // users.
      run.log.append(
          "[garden-ui] run failed: internal error (" + e.getClass().getSimpleName() + ")");
      state = RunState.FAILED;
    }
    finish(run, state, exitCode);
  }

  private void finish(RunRecord run, RunState state, Integer exitCode) {
    run.markFinished(state, exitCode, clock.instant());
    synchronized (lock) {
      activeEnvironments.remove(run.environment);
      evictHistory();
    }
    audit.record(
        new AuditEvent(
            "run.finished",
            run.requestedBy,
            run.environment,
            run.command,
            run.actions,
            run.id,
            state.name().toLowerCase(Locale.ROOT)));
  }

  /** Evicts the oldest finished runs beyond the history size; active runs are never evicted. */
  private void evictHistory() {
    var it = order.descendingIterator();
    while (order.size() > limits.historySize() && it.hasNext()) {
      UUID id = it.next();
      RunRecord r = runs.get(id);
      if (r != null && r.snapshot().state().isTerminal()) {
        it.remove();
        runs.remove(id);
      }
    }
  }

  /** Mutable run state; guarded by its own monitor. */
  private static final class RunRecord {
    private final UUID id;
    private final String environment;
    private final RunCommand command;
    private final List<String> actions;
    private final String requestedBy;
    private final Instant createdAt;
    private final LogTail log;
    private RunState state = RunState.QUEUED;
    private Instant startedAt;
    private Instant finishedAt;
    private Integer exitCode;

    RunRecord(
        UUID id,
        String environment,
        RunCommand command,
        List<String> actions,
        String requestedBy,
        Instant createdAt,
        int maxLogChars) {
      this.id = id;
      this.environment = environment;
      this.command = command;
      this.actions = actions;
      this.requestedBy = requestedBy;
      this.createdAt = createdAt;
      this.log = new LogTail(maxLogChars);
    }

    synchronized void markRunning(Instant at) {
      state = RunState.RUNNING;
      startedAt = at;
    }

    synchronized void markFinished(RunState s, Integer code, Instant at) {
      state = s;
      exitCode = code;
      finishedAt = at;
    }

    synchronized RunSnapshot snapshot() {
      return new RunSnapshot(
          id,
          environment,
          command,
          actions,
          state,
          requestedBy,
          createdAt,
          startedAt,
          finishedAt,
          exitCode,
          log.text(),
          log.truncated());
    }
  }
}
