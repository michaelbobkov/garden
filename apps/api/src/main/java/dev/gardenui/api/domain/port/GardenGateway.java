package dev.gardenui.api.domain.port;

import dev.gardenui.api.domain.model.GardenAction;
import dev.gardenui.api.domain.model.ProjectInfo;
import dev.gardenui.api.domain.model.RunCommand;
import dev.gardenui.api.domain.model.StatusSnapshot;
import java.time.Duration;
import java.util.List;
import java.util.function.Consumer;

/** Port to the Garden project (implemented by the CLI adapter in infra). */
public interface GardenGateway {

  ProjectInfo project();

  List<GardenAction> actions(String environment);

  StatusSnapshot statuses(String environment);

  /**
   * Runs a Garden command and streams its output lines to {@code lineSink}. Arguments must already
   * be validated by the caller.
   */
  ExecutionResult execute(
      RunCommand command,
      String environment,
      List<String> actionNames,
      Consumer<String> lineSink,
      Duration timeout);
}
