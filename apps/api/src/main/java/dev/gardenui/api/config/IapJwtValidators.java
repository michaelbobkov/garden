package dev.gardenui.api.config;

import java.util.List;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtValidators;

/**
 * Validators for Google IAP JWTs (ADR-0003): timestamps + issuer (Spring defaults), audience either
 * exact or limited to backend services of the configured project (residual risk R-2).
 */
public final class IapJwtValidators {

  private IapJwtValidators() {}

  public static OAuth2TokenValidator<Jwt> create(
      String issuer, String exactAudience, String projectNumber) {
    OAuth2TokenValidator<Jwt> audience =
        jwt -> {
          List<String> aud = jwt.getAudience();
          boolean ok =
              aud != null
                  && aud.stream()
                      .anyMatch(a ->
                          exactAudience != null && !exactAudience.isBlank()
                              ? a.equals(exactAudience)
                              : a.startsWith("/projects/" + projectNumber + "/"));
          return ok
              ? OAuth2TokenValidatorResult.success()
              : OAuth2TokenValidatorResult.failure(
                  new OAuth2Error("invalid_token", "audience not accepted", null));
        };
    return new DelegatingOAuth2TokenValidator<>(
        JwtValidators.createDefaultWithIssuer(issuer), audience);
  }
}
