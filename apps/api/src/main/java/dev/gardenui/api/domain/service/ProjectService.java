package dev.gardenui.api.domain.service;

import dev.gardenui.api.domain.error.UnknownEnvironmentException;
import dev.gardenui.api.domain.model.GardenAction;
import dev.gardenui.api.domain.model.ProjectInfo;
import dev.gardenui.api.domain.model.StatusSnapshot;
import dev.gardenui.api.domain.port.GardenGateway;
import dev.gardenui.api.domain.validation.ActionNames;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Read side: project, environments, actions and their states, limited to allowed environments. */
public final class ProjectService {

  private final GardenGateway gateway;
  private final Set<String> allowedEnvironments;

  public ProjectService(GardenGateway gateway, Set<String> allowedEnvironments) {
    this.gateway = Objects.requireNonNull(gateway);
    this.allowedEnvironments = Set.copyOf(allowedEnvironments);
  }

  /** Project with only the environments that are both defined in Garden and allowlisted. */
  public ProjectInfo project() {
    ProjectInfo raw = gateway.project();
    List<String> visible =
        raw.environments().stream().filter(allowedEnvironments::contains).toList();
    return new ProjectInfo(raw.name(), visible);
  }

  /** Returns the environment if it is well-formed, allowlisted and known to Garden. */
  public String requireEnvironment(String environment) {
    if (!ActionNames.isValidEnvironment(environment)
        || !allowedEnvironments.contains(environment)
        || !gateway.project().environments().contains(environment)) {
      throw new UnknownEnvironmentException();
    }
    return environment;
  }

  public List<GardenAction> actions(String environment) {
    return gateway.actions(requireEnvironment(environment));
  }

  public StatusSnapshot statuses(String environment) {
    return gateway.statuses(requireEnvironment(environment));
  }
}
