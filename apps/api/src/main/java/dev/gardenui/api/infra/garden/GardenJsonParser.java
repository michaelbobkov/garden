package dev.gardenui.api.infra.garden;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import dev.gardenui.api.domain.error.GardenCommandException;
import dev.gardenui.api.domain.model.ActionKind;
import dev.gardenui.api.domain.model.ActionState;
import dev.gardenui.api.domain.model.ActionStatus;
import dev.gardenui.api.domain.model.GardenAction;
import dev.gardenui.api.domain.model.ProjectInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Parses Garden CLI {@code --output json} envelopes (ADR-0002). Lenient about unknown fields so
 * that Garden minor upgrades do not break the UI; strict about the fields we rely on.
 */
public final class GardenJsonParser {

  private final JsonMapper mapper =
      JsonMapper.builder().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();

  public ProjectInfo parseProject(String json) {
    ConfigResult r = result(read(json, ConfigEnvelope.class));
    if (r.projectName() == null || r.allEnvironmentNames() == null) {
      throw invalid();
    }
    return new ProjectInfo(r.projectName(), r.allEnvironmentNames());
  }

  public List<GardenAction> parseActions(String json) {
    ActionsResult r = result(read(json, ActionsEnvelope.class));
    if (r.actions() == null) {
      throw invalid();
    }
    List<GardenAction> out = new ArrayList<>();
    for (RawAction a : r.actions()) {
      Optional<ActionKind> kind = ActionKind.fromGarden(a.kind());
      if (kind.isEmpty() || a.name() == null) {
        continue; // unknown kinds (future Garden versions) are ignored, not fatal
      }
      out.add(
          new GardenAction(
              kind.get().keyOf(a.name()),
              kind.get(),
              a.name(),
              a.type(),
              Boolean.TRUE.equals(a.disabled()),
              a.dependencies(),
              a.dependents()));
    }
    return List.copyOf(out);
  }

  public List<ActionStatus> parseStatuses(String json) {
    StatusResult r = result(read(json, StatusEnvelope.class));
    if (r.actions() == null) {
      throw invalid();
    }
    List<ActionStatus> out = new ArrayList<>();
    r.actions()
        .forEach((kindName, byName) ->
            ActionKind.fromGarden(kindName)
                .ifPresent(kind -> {
                  if (byName != null) {
                    byName.forEach((name, raw) ->
                        out.add(
                            new ActionStatus(
                                kind.keyOf(name),
                                ActionState.fromGarden(raw == null ? null : raw.state()))));
                  }
                }));
    return List.copyOf(out);
  }

  private <T extends Envelope<R>, R> T read(String json, Class<T> type) {
    try {
      T value = mapper.readValue(json, type);
      if (value == null) {
        throw invalid();
      }
      return value;
    } catch (JacksonException e) {
      throw invalid();
    }
  }

  private static <R> R result(Envelope<R> envelope) {
    if (!Boolean.TRUE.equals(envelope.success())) {
      String type =
          envelope.errors() == null
                  || envelope.errors().isEmpty()
                  || envelope.errors().getFirst().type() == null
              ? "unknown"
              : envelope.errors().getFirst().type();
      throw new GardenCommandException(sanitizeType(type), null);
    }
    if (envelope.result() == null) {
      throw invalid();
    }
    return envelope.result();
  }

  private static String sanitizeType(String type) {
    return type.matches("[a-z][a-z0-9-]{0,40}") ? type : "unknown";
  }

  private static GardenCommandException invalid() {
    return new GardenCommandException("invalid-output", null);
  }

  interface Envelope<R> {
    Boolean success();

    R result();

    List<GardenError> errors();
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record GardenError(String type) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record ConfigEnvelope(Boolean success, ConfigResult result, List<GardenError> errors)
      implements Envelope<ConfigResult> {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record ConfigResult(String projectName, List<String> allEnvironmentNames) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record ActionsEnvelope(Boolean success, ActionsResult result, List<GardenError> errors)
      implements Envelope<ActionsResult> {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record ActionsResult(List<RawAction> actions) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record RawAction(
      String name,
      String kind,
      String type,
      Boolean disabled,
      List<String> dependencies,
      List<String> dependents) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record StatusEnvelope(Boolean success, StatusResult result, List<GardenError> errors)
      implements Envelope<StatusResult> {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record StatusResult(Map<String, Map<String, RawStatus>> actions) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record RawStatus(String state) {}
}
