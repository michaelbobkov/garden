package dev.gardenui.api.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import dev.gardenui.api.domain.error.InvalidActionException;
import dev.gardenui.api.domain.error.RunCapacityException;
import dev.gardenui.api.domain.error.RunConflictException;
import dev.gardenui.api.domain.error.UnknownEnvironmentException;
import dev.gardenui.api.domain.model.RunCommand;
import dev.gardenui.api.domain.model.RunSnapshot;
import dev.gardenui.api.domain.model.RunState;
import dev.gardenui.api.domain.port.ExecutionResult;
import dev.gardenui.api.domain.service.ProjectService;
import dev.gardenui.api.domain.service.RunService;
import dev.gardenui.api.support.RecordingAuditLog;
import dev.gardenui.api.support.StubGardenGateway;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** A-U3 · threats D2, T1, R1. */
class RunServiceTest {

  private final StubGardenGateway gateway = new StubGardenGateway();
  private final RecordingAuditLog audit = new RecordingAuditLog();
  private final Clock clock = Clock.fixed(Instant.parse("2026-12-05T10:00:00Z"), ZoneOffset.UTC);
  private final ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor();
  private final ProjectService projects = new ProjectService(gateway, Set.of("local", "gcp"));

  private RunService service(int maxConcurrent, int history, int maxLogChars) {
    return new RunService(
        gateway,
        projects,
        audit,
        pool,
        clock,
        new RunService.Limits(maxConcurrent, history, maxLogChars, Duration.ofMinutes(5)));
  }

  @AfterEach
  void shutdown() {
    if (gateway.gate != null) {
      gateway.gate.countDown();
    }
    pool.shutdownNow();
  }

  private RunSnapshot awaitTerminal(RunService s, UUID id) {
    await()
        .atMost(Duration.ofSeconds(5))
        .until(() -> s.find(id).map(r -> r.state().isTerminal()).orElse(false));
    return s.find(id).orElseThrow();
  }

  @Test
  void successfulRunRecordsLogAndStates() {
    var s = service(2, 10, 10_000);
    var created = s.start("local", RunCommand.DEPLOY, List.of("api", "web"), "op@example.com");

    assertThat(created.state()).isIn(RunState.QUEUED, RunState.RUNNING, RunState.SUCCEEDED);
    assertThat(created.requestedBy()).isEqualTo("op@example.com");
    assertThat(created.createdAt()).isEqualTo(clock.instant());

    var done = awaitTerminal(s, created.id());
    assertThat(done.state()).isEqualTo(RunState.SUCCEEDED);
    assertThat(done.exitCode()).isZero();
    assertThat(done.startedAt()).isNotNull();
    assertThat(done.finishedAt()).isNotNull();
    assertThat(done.log()).contains("deploying").contains("done");
    assertThat(done.log()).doesNotContain("\u001B[");
    assertThat(gateway.executions).containsExactly(List.of("deploy", "local", "api", "web"));
  }

  @Test
  void nonZeroExitMarksFailed() {
    gateway.result = new ExecutionResult(1, false);
    var s = service(2, 10, 10_000);
    var done = awaitTerminal(s, s.start("local", RunCommand.TEST, List.of("api-smoke"), "op").id());
    assertThat(done.state()).isEqualTo(RunState.FAILED);
    assertThat(done.exitCode()).isEqualTo(1);
  }

  @Test
  void timeoutMarksTimedOut() {
    gateway.result = new ExecutionResult(-1, true);
    var s = service(2, 10, 10_000);
    var done = awaitTerminal(s, s.start("local", RunCommand.BUILD, List.of("api"), "op").id());
    assertThat(done.state()).isEqualTo(RunState.TIMED_OUT);
  }

  @Test
  void gatewayExceptionMarksFailedWithoutLeakingDetails() {
    gateway.executeFailure = new IllegalStateException("/secret/path/kubeconfig exploded");
    var s = service(2, 10, 10_000);
    var done = awaitTerminal(s, s.start("local", RunCommand.DEPLOY, List.of("api"), "op").id());
    assertThat(done.state()).isEqualTo(RunState.FAILED);
    assertThat(done.log()).doesNotContain("/secret/path");
  }

  @Test
  void oneActiveRunPerEnvironment() {
    gateway.gate = new CountDownLatch(1);
    var s = service(5, 10, 10_000);
    var first = s.start("local", RunCommand.DEPLOY, List.of("api"), "op");
    await().until(() -> s.find(first.id()).orElseThrow().state() == RunState.RUNNING);

    assertThatThrownBy(() -> s.start("local", RunCommand.TEST, List.of("api-smoke"), "op"))
        .isInstanceOf(RunConflictException.class);
    // a different environment is still allowed
    var other = s.start("gcp", RunCommand.DEPLOY, List.of("api"), "op");
    assertThat(other.environment()).isEqualTo("gcp");

    gateway.gate.countDown();
    awaitTerminal(s, first.id());
    // slot released after completion
    awaitTerminal(s, other.id());
    assertThat(s.start("local", RunCommand.DEPLOY, List.of("api"), "op")).isNotNull();
  }

  @Test
  void globalConcurrencyCap() {
    gateway.gate = new CountDownLatch(1);
    var s = service(1, 10, 10_000);
    var first = s.start("local", RunCommand.DEPLOY, List.of("api"), "op");
    await().until(() -> s.find(first.id()).orElseThrow().state() == RunState.RUNNING);
    assertThatThrownBy(() -> s.start("gcp", RunCommand.DEPLOY, List.of("api"), "op"))
        .isInstanceOf(RunCapacityException.class);
  }

  @Test
  void rejectsActionsOfWrongKindUnknownOrDisabled() {
    var s = service(2, 10, 10_000);
    // "api-smoke" is a Test, not a Deploy
    assertThatThrownBy(() -> s.start("local", RunCommand.DEPLOY, List.of("api-smoke"), "op"))
        .isInstanceOf(InvalidActionException.class);
    assertThatThrownBy(() -> s.start("local", RunCommand.DEPLOY, List.of("nope"), "op"))
        .isInstanceOf(InvalidActionException.class);
    assertThatThrownBy(() -> s.start("local", RunCommand.DEPLOY, List.of("edge"), "op"))
        .isInstanceOf(InvalidActionException.class);
    assertThatThrownBy(() -> s.start("local", RunCommand.DEPLOY, List.of("--force"), "op"))
        .isInstanceOf(InvalidActionException.class);
    assertThatThrownBy(() -> s.start("local", RunCommand.DEPLOY, List.of(), "op"))
        .isInstanceOf(InvalidActionException.class);
    assertThat(gateway.executions).isEmpty();
  }

  @Test
  void rejectsUnknownEnvironment() {
    var s = service(2, 10, 10_000);
    assertThatThrownBy(() -> s.start("prod", RunCommand.DEPLOY, List.of("api"), "op"))
        .isInstanceOf(UnknownEnvironmentException.class);
  }

  @Test
  void duplicateActionNamesAreCollapsed() {
    var s = service(2, 10, 10_000);
    var run = s.start("local", RunCommand.DEPLOY, List.of("api", "api"), "op");
    assertThat(run.actions()).containsExactly("api");
  }

  @Test
  void logIsTruncatedToTail() {
    gateway.outputLines =
        java.util.stream.IntStream.range(0, 200).mapToObj(i -> "line-" + i).toList();
    var s = service(2, 10, 100);
    var done = awaitTerminal(s, s.start("local", RunCommand.DEPLOY, List.of("api"), "op").id());
    assertThat(done.logTruncated()).isTrue();
    assertThat(done.log().length()).isLessThanOrEqualTo(100);
    assertThat(done.log()).contains("line-199").doesNotContain("line-0\n");
  }

  @Test
  void controlCharactersAreStripped() {
    gateway.outputLines = List.of("ok\u0007bell\u001B]0;title\u0007", "tab\tkept");
    var s = service(2, 10, 1000);
    var done = awaitTerminal(s, s.start("local", RunCommand.DEPLOY, List.of("api"), "op").id());
    assertThat(done.log()).doesNotContain("\u0007").doesNotContain("\u001B").contains("tab\tkept");
  }

  @Test
  void historyIsBoundedAndNewestFirst() {
    var s = service(2, 3, 1000);
    UUID last = null;
    for (int i = 0; i < 5; i++) {
      last =
          awaitTerminal(s, s.start("local", RunCommand.DEPLOY, List.of("api"), "op" + i).id()).id();
    }
    var recent = s.recent(50);
    assertThat(recent).hasSize(3);
    assertThat(recent.getFirst().id()).isEqualTo(last);
    assertThat(s.recent(1)).hasSize(1);
  }

  @Test
  void auditsRequestAndOutcome() {
    var s = service(2, 10, 1000);
    var run = s.start("local", RunCommand.DEPLOY, List.of("api"), "op@example.com");
    awaitTerminal(s, run.id());
    await().until(() -> audit.events.size() >= 2);
    assertThat(audit.events.get(0).event()).isEqualTo("run.requested");
    assertThat(audit.events.get(0).principal()).isEqualTo("op@example.com");
    assertThat(audit.events.get(1).event()).isEqualTo("run.finished");
    assertThat(audit.events.get(1).outcome()).isEqualTo("succeeded");
    assertThat(audit.events.get(1).runId()).isEqualTo(run.id());
  }
}
