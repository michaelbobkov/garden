package dev.gardenui.api.api;

import dev.gardenui.api.api.Dtos.ActionListResponse;
import dev.gardenui.api.api.Dtos.ActionResponse;
import dev.gardenui.api.api.Dtos.ProjectResponse;
import dev.gardenui.api.api.Dtos.StatusListResponse;
import dev.gardenui.api.api.Dtos.StatusResponse;
import dev.gardenui.api.domain.service.ProjectService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class ProjectController {

  private final ProjectService projects;

  public ProjectController(ProjectService projects) {
    this.projects = projects;
  }

  @GetMapping("/project")
  ProjectResponse project() {
    var p = projects.project();
    return new ProjectResponse(p.name(), p.environments());
  }

  @GetMapping("/environments/{environment}/actions")
  ActionListResponse actions(@PathVariable String environment) {
    var actions = projects.actions(environment).stream().map(ActionResponse::of).toList();
    return new ActionListResponse(environment, actions);
  }

  @GetMapping("/environments/{environment}/status")
  StatusListResponse status(@PathVariable String environment) {
    var snapshot = projects.statuses(environment);
    return new StatusListResponse(
        environment,
        snapshot.fetchedAt(),
        snapshot.statuses().stream().map(StatusResponse::of).toList());
  }
}
