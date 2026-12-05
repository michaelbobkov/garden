package dev.gardenui.api.support;

import dev.gardenui.api.domain.port.AuditEvent;
import dev.gardenui.api.domain.port.AuditLog;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public final class RecordingAuditLog implements AuditLog {
  public final List<AuditEvent> events = new CopyOnWriteArrayList<>();

  @Override
  public void record(AuditEvent event) {
    events.add(event);
  }
}
