package dev.gardenui.api.config;

import com.github.benmanes.caffeine.cache.Ticker;
import dev.gardenui.api.domain.port.AuditLog;
import dev.gardenui.api.domain.port.GardenGateway;
import dev.gardenui.api.domain.service.ProjectService;
import dev.gardenui.api.domain.service.RunService;
import dev.gardenui.api.infra.audit.Slf4jAuditLog;
import dev.gardenui.api.infra.garden.CachingGardenGateway;
import dev.gardenui.api.infra.garden.GardenCliGateway;
import dev.gardenui.api.infra.garden.GardenHomes;
import dev.gardenui.api.infra.garden.GardenJsonParser;
import dev.gardenui.api.infra.garden.ProcessRunner;
import dev.gardenui.api.infra.garden.QueryLimiter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the framework-free domain to the infrastructure adapters. */
@Configuration
public class ApplicationConfig {

  /** Non-secret variables a Garden subprocess needs (everything else is withheld, threat I3). */
  static final List<String> BASE_ENV =
      List.of(
          "PATH",
          "HOME",
          "USER",
          "KUBECONFIG",
          "LANG",
          "TMPDIR",
          // Windows (local development)
          "SYSTEMROOT",
          "SystemRoot",
          "PATHEXT",
          "COMSPEC",
          "APPDATA",
          "LOCALAPPDATA",
          "USERPROFILE",
          "TEMP",
          "TMP",
          "ProgramFiles",
          "ProgramData");

  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }

  @Bean
  GardenGateway gardenGateway(AppProperties props, Clock clock) {
    var g = props.garden();
    Path root = g.projectRoot().toAbsolutePath().normalize();
    if (!Files.isDirectory(root)) {
      throw new IllegalStateException("APP_GARDEN_PROJECT_ROOT is not a directory: " + root);
    }
    var cli =
        new GardenCliGateway(
            new ProcessRunner(subprocessEnvironment(g.passthroughEnv(), System.getenv())),
            new GardenJsonParser(),
            new GardenCliGateway.Settings(g.binary(), root, g.queryTimeout(), g.maxOutputBytes()),
            new QueryLimiter(g.maxConcurrentQueries(), g.queryQueueTimeout()),
            new GardenHomes(Path.of(System.getProperty("user.home"))),
            clock);
    var c = props.cache();
    return new CachingGardenGateway(
        cli,
        new CachingGardenGateway.Ttls(c.projectTtl(), c.actionsTtl(), c.statusTtl()),
        Ticker.systemTicker());
  }

  static Map<String, String> subprocessEnvironment(
      List<String> passthrough, Map<String, String> parent) {
    Map<String, String> env = new LinkedHashMap<>();
    for (String name : BASE_ENV) {
      if (parent.containsKey(name)) {
        env.put(name, parent.get(name));
      }
    }
    for (String name : passthrough) {
      if (parent.containsKey(name)) {
        env.put(name, parent.get(name));
      }
    }
    env.put("GARDEN_DISABLE_ANALYTICS", "true");
    env.put("GARDEN_DISABLE_VERSION_CHECK", "true");
    env.put("NO_COLOR", "1");
    env.put("FORCE_COLOR", "0");
    env.put("CI", "true");
    return env;
  }

  @Bean
  ProjectService projectService(GardenGateway gardenGateway, AppProperties props) {
    return new ProjectService(gardenGateway, Set.copyOf(props.garden().environments()));
  }

  @Bean(destroyMethod = "shutdown")
  ExecutorService runExecutor() {
    return Executors.newVirtualThreadPerTaskExecutor();
  }

  @Bean
  AuditLog auditLog() {
    return new Slf4jAuditLog();
  }

  @Bean
  RunService runService(
      GardenGateway gardenGateway,
      ProjectService projectService,
      AuditLog auditLog,
      ExecutorService runExecutor,
      Clock clock,
      AppProperties props) {
    var r = props.runs();
    return new RunService(
        gardenGateway,
        projectService,
        auditLog,
        runExecutor,
        clock,
        new RunService.Limits(
            r.maxConcurrent(), r.historySize(), r.maxLogChars(), props.garden().runTimeout()));
  }
}
