package dev.gardenui.api.infra.audit;

import dev.gardenui.api.domain.port.AuditEvent;
import dev.gardenui.api.domain.port.AuditLog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Writes audit events as structured key/values on the {@code audit} logger (OWASP A09). */
public final class Slf4jAuditLog implements AuditLog {

  private static final Logger LOG = LoggerFactory.getLogger("audit");

  @Override
  public void record(AuditEvent e) {
    LOG.atInfo()
        .addKeyValue("event", e.event())
        .addKeyValue("principal", e.principal())
        .addKeyValue("environment", e.environment())
        .addKeyValue("command", e.command().cliName())
        .addKeyValue("actions", String.join(",", e.actions()))
        .addKeyValue("runId", e.runId())
        .addKeyValue("outcome", e.outcome())
        .log("audit {}", e.event());
  }
}
