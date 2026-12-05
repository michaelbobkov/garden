package dev.gardenui.api.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.gardenui.api.domain.error.GardenCommandException;
import dev.gardenui.api.infra.garden.ProcessRunner;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/** A-I1 · threats T1 (no shell), I3 (sanitised env), D2 (timeout, output cap). */
@DisabledOnOs(OS.WINDOWS)
class ProcessRunnerIT {

  @TempDir Path tmp;

  private final ProcessRunner runner =
      new ProcessRunner(Map.of("PATH", "/usr/local/bin:/usr/bin:/bin", "ONLY_THIS", "visible"));

  private Path script(String body) throws IOException {
    Path p = tmp.resolve("s" + System.nanoTime() + ".sh");
    Files.writeString(p, "#!/bin/sh\n" + body + "\n", StandardCharsets.UTF_8);
    p.toFile().setExecutable(true);
    return p;
  }

  @Test
  void argumentsAreNotShellInterpreted() throws IOException {
    Path marker = tmp.resolve("pwned");
    Path s = script("for a in \"$@\"; do printf '%s\n' \"$a\"; done");
    var hostile = "$(touch " + marker + ")";
    var r =
        runner.run(
            List.of(s.toString(), hostile, "a;b", "`id`"), tmp, Duration.ofSeconds(5), 10_000);
    assertThat(r.exitCode()).isZero();
    assertThat(r.stdout().lines()).containsExactly(hostile, "a;b", "`id`");
    assertThat(marker).doesNotExist();
  }

  @Test
  void environmentIsSanitised() throws IOException {
    Path s = script("env");
    var r = runner.run(List.of(s.toString()), tmp, Duration.ofSeconds(5), 100_000);
    assertThat(r.stdout()).contains("ONLY_THIS=visible");
    assertThat(r.stdout())
        .doesNotContain("GARDEN_UI_TEST_PARENT_SECRET")
        .doesNotContain("must-not-leak");
  }

  @Test
  void timeoutKillsProcess() throws IOException {
    Path s = script("sleep 30");
    long start = System.nanoTime();
    var r = runner.run(List.of(s.toString()), tmp, Duration.ofMillis(300), 1000);
    assertThat(r.timedOut()).isTrue();
    assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(10));
  }

  @Test
  void outputCapAbortsProcess() throws IOException {
    Path s =
        script(
            "i=0; while [ $i -lt 100000 ]; do echo xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx; i=$((i+1)); done");
    assertThatThrownBy(() -> runner.run(List.of(s.toString()), tmp, Duration.ofSeconds(20), 1000))
        .isInstanceOf(GardenCommandException.class);
  }

  @Test
  void streamDeliversMergedLinesAndExitCode() throws IOException {
    Path s = script("echo out; echo err >&2; exit 3");
    List<String> lines = new ArrayList<>();
    var r = runner.stream(List.of(s.toString()), tmp, Duration.ofSeconds(5), lines::add);
    assertThat(r.exitCode()).isEqualTo(3);
    assertThat(r.timedOut()).isFalse();
    assertThat(lines).containsExactlyInAnyOrder("out", "err");
  }

  @Test
  void streamTimeoutKillsProcess() throws IOException {
    Path s = script("echo started; sleep 30");
    List<String> lines = new ArrayList<>();
    var r = runner.stream(List.of(s.toString()), tmp, Duration.ofMillis(500), lines::add);
    assertThat(r.timedOut()).isTrue();
    assertThat(lines).contains("started");
  }
}
