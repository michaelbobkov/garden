package dev.gardenui.api.domain.port;

/** Outcome of a Garden command: exit code, or {@code timedOut=true} if it was killed. */
public record ExecutionResult(int exitCode, boolean timedOut) {}
