package dev.gardenui.api.domain.port;

import dev.gardenui.api.domain.model.RunCommand;
import java.util.List;
import java.util.UUID;

/** Security-relevant event (OWASP A09). Never contains tokens or log contents. */
public record AuditEvent(
    String event,
    String principal,
    String environment,
    RunCommand command,
    List<String> actions,
    UUID runId,
    String outcome) {

  public AuditEvent {
    actions = List.copyOf(actions);
  }
}
