package dev.gardenui.api.api;

import dev.gardenui.api.api.Dtos.RunListResponse;
import dev.gardenui.api.api.Dtos.RunRequest;
import dev.gardenui.api.api.Dtos.RunResponse;
import dev.gardenui.api.api.Dtos.RunSummaryResponse;
import dev.gardenui.api.domain.error.RunNotFoundException;
import dev.gardenui.api.domain.service.RunService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class RunController {

  private final RunService runs;

  public RunController(RunService runs) {
    this.runs = runs;
  }

  @PostMapping("/environments/{environment}/runs")
  ResponseEntity<RunResponse> start(
      @PathVariable String environment,
      @Valid @RequestBody RunRequest request,
      Authentication authentication) {
    var run =
        runs.start(
            environment, request.command().command(), request.actions(), authentication.getName());
    return ResponseEntity.accepted()
        .location(URI.create("/api/v1/runs/" + run.id()))
        .body(RunResponse.of(run));
  }

  @GetMapping("/runs")
  RunListResponse recent(@RequestParam(defaultValue = "20") @Min(1) @Max(50) int limit) {
    return new RunListResponse(runs.recent(limit).stream().map(RunSummaryResponse::of).toList());
  }

  @GetMapping("/runs/{runId}")
  RunResponse get(@PathVariable UUID runId) {
    return runs.find(runId).map(RunResponse::of).orElseThrow(RunNotFoundException::new);
  }
}
