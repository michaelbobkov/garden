package dev.gardenui.api.infra.garden;

import dev.gardenui.api.domain.error.GardenCommandException;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Executes a process from an argv vector (never through a shell), with an explicit environment (the
 * parent environment is NOT inherited), a timeout and an output cap. Threats T1, I3, D2.
 */
public final class ProcessRunner {

  /** Result of a finished (or killed) process. */
  public record Result(int exitCode, String stdout, boolean timedOut) {}

  private static final Duration READER_JOIN = Duration.ofSeconds(5);

  private final Map<String, String> environment;

  public ProcessRunner(Map<String, String> environment) {
    this.environment = Map.copyOf(environment);
  }

  /** Runs to completion and captures stdout (stderr is discarded) up to {@code maxBytes}. */
  public Result run(List<String> command, Path workDir, Duration timeout, long maxBytes) {
    return run(command, workDir, timeout, maxBytes, Map.of());
  }

  /** Like {@link #run(List, Path, Duration, long)} with extra variables layered on the base env. */
  public Result run(
      List<String> command,
      Path workDir,
      Duration timeout,
      long maxBytes,
      Map<String, String> extraEnv) {
    ProcessBuilder pb =
        builder(command, workDir, extraEnv).redirectError(ProcessBuilder.Redirect.DISCARD);
    Process process = start(pb);
    var out = new ByteArrayOutputStream();
    var overflow = new AtomicBoolean();
    Thread reader =
        Thread.ofVirtual()
            .start(() -> copyBounded(process.getInputStream(), out, maxBytes, overflow, process));
    boolean finished = waitFor(process, timeout);
    if (!finished) {
      kill(process);
    }
    join(reader);
    if (overflow.get()) {
      throw new GardenCommandException("output-too-large", null);
    }
    if (!finished) {
      return new Result(-1, "", true);
    }
    return new Result(process.exitValue(), out.toString(StandardCharsets.UTF_8), false);
  }

  /** Runs to completion streaming merged stdout+stderr lines to {@code lineSink}. */
  public Result stream(
      List<String> command, Path workDir, Duration timeout, Consumer<String> lineSink) {
    return stream(command, workDir, timeout, lineSink, Map.of());
  }

  /** Like {@link #stream(List, Path, Duration, Consumer)} with extra environment variables. */
  public Result stream(
      List<String> command,
      Path workDir,
      Duration timeout,
      Consumer<String> lineSink,
      Map<String, String> extraEnv) {
    ProcessBuilder pb = builder(command, workDir, extraEnv).redirectErrorStream(true);
    Process process = start(pb);
    Thread reader =
        Thread.ofVirtual()
            .start(() -> {
              try (var r =
                  new BufferedReader(
                      new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                  lineSink.accept(line);
                }
              } catch (IOException ignored) {
                // stream closed because the process was killed
              }
            });
    boolean finished = waitFor(process, timeout);
    if (!finished) {
      kill(process);
    }
    join(reader);
    return finished ? new Result(process.exitValue(), "", false) : new Result(-1, "", true);
  }

  private ProcessBuilder builder(List<String> command, Path workDir, Map<String, String> extraEnv) {
    // Reviewed false positive: argv vector with no shell; the binary is fixed by config and user
    // input is only action/env names that passed ActionNames / the env allowlist (A-U2, A-I1).
    // nosemgrep: java.lang.security.audit.command-injection-process-builder.command-injection-process-builder
    ProcessBuilder pb = new ProcessBuilder(List.copyOf(command)).directory(workDir.toFile());
    Map<String, String> env = pb.environment();
    env.clear();
    env.putAll(environment);
    env.putAll(extraEnv);
    return pb;
  }

  private static Process start(ProcessBuilder pb) {
    try {
      return pb.start();
    } catch (IOException e) {
      throw new GardenCommandException("cli-not-startable", null);
    }
  }

  private static boolean waitFor(Process process, Duration timeout) {
    try {
      return process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      kill(process);
      throw new GardenCommandException("interrupted", null);
    }
  }

  private static void kill(Process process) {
    process.descendants().forEach(ProcessHandle::destroyForcibly);
    process.destroyForcibly();
  }

  private static void join(Thread reader) {
    try {
      reader.join(READER_JOIN);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  private static void copyBounded(
      InputStream in, ByteArrayOutputStream out, long max, AtomicBoolean overflow, Process p) {
    byte[] buf = new byte[8192];
    long total = 0;
    try (in) {
      int n;
      while ((n = in.read(buf)) != -1) {
        total += n;
        if (total > max) {
          overflow.set(true);
          kill(p);
          return;
        }
        out.write(buf, 0, n);
      }
    } catch (IOException e) {
      if (!overflow.get() && p.isAlive()) {
        throw new UncheckedIOException(e);
      }
    }
  }
}
