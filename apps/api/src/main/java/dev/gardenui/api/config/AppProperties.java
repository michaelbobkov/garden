package dev.gardenui.api.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The single typed view of the environment (APP_* variables). Invalid or missing settings abort
 * startup (fail fast, OWASP A02). See docs/spec/services/api.md §7.
 */
@Validated
@ConfigurationProperties("app")
public record AppProperties(
    @NotNull DeploymentEnvironment environment,
    @NotNull AuthMode authMode,
    @Valid @NotNull Iap iap,
    List<String> operatorEmails,
    @Valid @NotNull Garden garden,
    @Valid @NotNull Runs runs,
    @Valid @NotNull Cache cache) {

  public AppProperties {
    operatorEmails = operatorEmails == null ? List.of() : List.copyOf(operatorEmails);
    if (authMode == AuthMode.NONE && environment != DeploymentEnvironment.LOCAL) {
      throw new IllegalArgumentException(
          "APP_AUTH_MODE=none is only allowed when APP_ENVIRONMENT=local");
    }
    if (authMode == AuthMode.IAP
        && (iap == null || iap.projectNumber() == null || iap.projectNumber().isBlank())) {
      throw new IllegalArgumentException(
          "APP_IAP_PROJECT_NUMBER is required when APP_AUTH_MODE=iap");
    }
  }

  /** Lower-cased operator emails for case-insensitive comparison. */
  public Set<String> operatorEmailSet() {
    return operatorEmails.stream()
        .map(String::trim)
        .filter(s -> !s.isEmpty())
        .map(s -> s.toLowerCase(Locale.ROOT))
        .collect(Collectors.toUnmodifiableSet());
  }

  public enum DeploymentEnvironment {
    LOCAL,
    TEST,
    STAGING,
    PROD
  }

  public enum AuthMode {
    IAP,
    NONE
  }

  public record Iap(
      // blank = unset (manifests render missing values as empty strings)
      @Pattern(regexp = "(\\d{1,20})?") String projectNumber,
      @Pattern(regexp = "(/projects/\\d+/(global|apps)/.+)?") String audience,
      @NotBlank String issuer,
      @NotBlank @Pattern(regexp = "https://.+") String jwksUri) {}

  public record Garden(
      @NotBlank String binary,
      @NotNull Path projectRoot,
      @NotEmpty List<@Pattern(regexp = "^[a-z0-9][a-z0-9-]{0,62}$") String> environments,
      List<@Pattern(regexp = "^[A-Z_][A-Z0-9_]{0,63}$") String> passthroughEnv,
      @NotNull Duration queryTimeout,
      @NotNull Duration runTimeout,
      @Min(1024) long maxOutputBytes,
      @Min(1) @Max(32) int maxConcurrentQueries,
      @NotNull Duration queryQueueTimeout) {

    public Garden {
      binary = binary == null || binary.isBlank() ? "garden" : binary;
      environments = environments == null ? List.of() : List.copyOf(environments);
      passthroughEnv = passthroughEnv == null ? List.of() : List.copyOf(passthroughEnv);
    }
  }

  public record Runs(
      @Min(1) @Max(16) int maxConcurrent,
      @Min(1) @Max(1000) int historySize,
      @Min(1024) @Max(4_194_304) int maxLogChars) {}

  public record Cache(
      @NotNull Duration projectTtl, @NotNull Duration actionsTtl, @NotNull Duration statusTtl) {}
}
