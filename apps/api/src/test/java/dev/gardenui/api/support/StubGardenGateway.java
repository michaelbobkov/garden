package dev.gardenui.api.support;

import dev.gardenui.api.domain.model.ActionKind;
import dev.gardenui.api.domain.model.ActionState;
import dev.gardenui.api.domain.model.ActionStatus;
import dev.gardenui.api.domain.model.GardenAction;
import dev.gardenui.api.domain.model.ProjectInfo;
import dev.gardenui.api.domain.model.RunCommand;
import dev.gardenui.api.domain.model.StatusSnapshot;
import dev.gardenui.api.domain.port.ExecutionResult;
import dev.gardenui.api.domain.port.GardenGateway;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/** In-memory GardenGateway for unit and slice tests. */
public final class StubGardenGateway implements GardenGateway {

  public final AtomicInteger projectCalls = new AtomicInteger();
  public final AtomicInteger actionCalls = new AtomicInteger();
  public final AtomicInteger statusCalls = new AtomicInteger();
  public final List<List<String>> executions = new CopyOnWriteArrayList<>();

  public volatile ProjectInfo project =
      new ProjectInfo("garden-ui", List.of("local", "gcp", "other"));
  public volatile List<GardenAction> actions = defaultActions();
  public volatile List<String> outputLines =
      List.of("\u001B[32mℹ garden\u001B[39m deploying", "done");
  public volatile ExecutionResult result = new ExecutionResult(0, false);
  public volatile RuntimeException failure;
  public volatile RuntimeException executeFailure;

  /** When set, execute() blocks until released (to observe RUNNING state / limits). */
  public volatile CountDownLatch gate;

  public static List<GardenAction> defaultActions() {
    return List.of(
        new GardenAction(
            "build.api",
            ActionKind.BUILD,
            "api",
            "container",
            false,
            List.of(),
            List.of("deploy.api")),
        new GardenAction(
            "deploy.api",
            ActionKind.DEPLOY,
            "api",
            "kubernetes",
            false,
            List.of("build.api"),
            List.of("test.api-smoke")),
        new GardenAction(
            "deploy.web", ActionKind.DEPLOY, "web", "kubernetes", false, List.of(), List.of()),
        new GardenAction(
            "deploy.edge", ActionKind.DEPLOY, "edge", "kubernetes", true, List.of(), List.of()),
        new GardenAction(
            "test.api-smoke",
            ActionKind.TEST,
            "api-smoke",
            "exec",
            false,
            List.of("deploy.api"),
            List.of()));
  }

  @Override
  public ProjectInfo project() {
    projectCalls.incrementAndGet();
    throwIfFailing();
    return project;
  }

  @Override
  public List<GardenAction> actions(String environment) {
    actionCalls.incrementAndGet();
    throwIfFailing();
    return actions;
  }

  @Override
  public StatusSnapshot statuses(String environment) {
    statusCalls.incrementAndGet();
    throwIfFailing();
    return new StatusSnapshot(
        Instant.parse("2026-12-05T12:00:00Z"),
        List.of(
            new ActionStatus("build.api", ActionState.READY),
            new ActionStatus("deploy.api", ActionState.PROCESSING)));
  }

  @Override
  public ExecutionResult execute(
      RunCommand command,
      String environment,
      List<String> actionNames,
      Consumer<String> lineSink,
      Duration timeout) {
    List<String> call = new ArrayList<>();
    call.add(command.cliName());
    call.add(environment);
    call.addAll(actionNames);
    executions.add(call);
    CountDownLatch g = gate;
    if (g != null) {
      try {
        if (!g.await(10, TimeUnit.SECONDS)) {
          throw new IllegalStateException("gate not released");
        }
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new IllegalStateException(e);
      }
    }
    RuntimeException ef = executeFailure;
    if (ef != null) {
      throw ef;
    }
    outputLines.forEach(lineSink);
    return result;
  }

  private void throwIfFailing() {
    RuntimeException f = failure;
    if (f != null) {
      throw f;
    }
  }
}
