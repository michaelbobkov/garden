package dev.gardenui.api.unit;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gardenui.api.config.AppProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

/** A-U7 · threats S2 (auth disabled outside local) and A02 (fail fast on bad config). */
class AuthModeGuardTest {

  @Configuration
  @EnableConfigurationProperties(AppProperties.class)
  static class PropsOnly {}

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withUserConfiguration(PropsOnly.class)
          .withPropertyValues(
              "app.garden.project-root=src/test/resources/garden/project",
              "app.garden.environments=local",
              "app.garden.query-timeout=10s",
              "app.garden.run-timeout=1m",
              "app.garden.max-output-bytes=1000000",
              "app.garden.max-concurrent-queries=2",
              "app.garden.query-queue-timeout=1s",
              "app.runs.max-concurrent=1",
              "app.runs.history-size=10",
              "app.runs.max-log-chars=4096",
              "app.cache.project-ttl=1m",
              "app.cache.actions-ttl=1m",
              "app.cache.status-ttl=1m",
              "app.iap.issuer=https://cloud.google.com/iap",
              "app.iap.jwks-uri=https://www.gstatic.com/iap/verify/public_key-jwk");

  @Test
  void noneModeAllowedOnlyLocally() {
    runner
        .withPropertyValues("app.environment=local", "app.auth-mode=none")
        .run(ctx -> assertThat(ctx).hasNotFailed());
    runner
        .withPropertyValues("app.environment=prod", "app.auth-mode=none")
        .run(ctx -> assertThat(ctx).hasFailed());
    runner
        .withPropertyValues("app.environment=staging", "app.auth-mode=none")
        .run(ctx -> assertThat(ctx).hasFailed());
  }

  @Test
  void iapModeRequiresProjectNumber() {
    runner
        .withPropertyValues("app.environment=prod", "app.auth-mode=iap")
        .run(ctx -> assertThat(ctx).hasFailed());
    runner
        .withPropertyValues(
            "app.environment=prod", "app.auth-mode=iap", "app.iap.project-number=123456789012")
        .run(ctx -> assertThat(ctx).hasNotFailed());
  }

  @Test
  void blankOptionalIapSettingsAreTreatedAsUnset() {
    // Kubernetes manifests render unset values as empty strings (local env).
    runner
        .withPropertyValues(
            "app.environment=local",
            "app.auth-mode=none",
            "app.iap.project-number=",
            "app.iap.audience=")
        .run(ctx -> assertThat(ctx).hasNotFailed());
    runner
        .withPropertyValues(
            "app.environment=prod",
            "app.auth-mode=iap",
            "app.iap.project-number=123456789012",
            "app.iap.audience=")
        .run(ctx -> assertThat(ctx).hasNotFailed());
    runner
        .withPropertyValues(
            "app.environment=prod",
            "app.auth-mode=iap",
            "app.iap.project-number=",
            "app.iap.audience=/projects/1/global/backendServices/2")
        .run(ctx -> assertThat(ctx).hasFailed());
    runner
        .withPropertyValues(
            "app.environment=prod",
            "app.auth-mode=iap",
            "app.iap.project-number=123",
            "app.iap.audience=not-an-audience")
        .run(ctx -> assertThat(ctx).hasFailed());
  }

  @Test
  void missingRequiredSettingsFailStartup() {
    new ApplicationContextRunner()
        .withUserConfiguration(PropsOnly.class)
        .withPropertyValues("app.environment=local", "app.auth-mode=none")
        .run(ctx -> assertThat(ctx).hasFailed());
  }
}
