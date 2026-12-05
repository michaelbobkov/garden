package dev.gardenui.api.domain.port;

public interface AuditLog {
  void record(AuditEvent event);
}
