package dev.gardenui.api.domain.service;

import java.util.regex.Pattern;

/** Bounded tail of a run log; strips ANSI escapes and control characters (threats D2, I4). */
final class LogTail {

  private static final Pattern ANSI =
      Pattern.compile(
          "\u001B(?:\\[[0-?]*[ -/]*[@-~]|\\][^\u0007\u001B]*(?:\u0007|\u001B\\\\)?|[@-Z\\\\-_])");
  private static final Pattern CONTROL = Pattern.compile("[\\p{Cntrl}&&[^\t]]");

  private final int maxChars;
  private final StringBuilder buffer = new StringBuilder();
  private boolean truncated;

  LogTail(int maxChars) {
    this.maxChars = maxChars;
  }

  synchronized void append(String line) {
    String clean = CONTROL.matcher(ANSI.matcher(line).replaceAll("")).replaceAll("");
    buffer.append(clean).append('\n');
    int overflow = buffer.length() - maxChars;
    if (overflow > 0) {
      int cut = buffer.indexOf("\n", overflow);
      buffer.delete(0, cut < 0 || cut + 1 > buffer.length() ? overflow : cut + 1);
      if (buffer.length() > maxChars) {
        buffer.delete(0, buffer.length() - maxChars);
      }
      truncated = true;
    }
  }

  synchronized String text() {
    return buffer.toString();
  }

  synchronized boolean truncated() {
    return truncated;
  }
}
