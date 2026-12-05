package dev.gardenui.api.config;

import dev.gardenui.api.config.AppProperties.AuthMode;
import jakarta.servlet.DispatcherType;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import tools.jackson.databind.json.JsonMapper;

/**
 * Authentication (IAP JWT via Spring OAuth2 Resource Server), role-based authorization with deny by
 * default, SPA CSRF, stateless sessions and security headers. ADR-0003, ADR-0006.
 */
@Configuration
public class SecurityConfig {

  public static final String IAP_HEADER = "x-goog-iap-jwt-assertion";
  static final String ROLE_VIEWER = "ROLE_VIEWER";
  static final String ROLE_OPERATOR = "ROLE_OPERATOR";

  @Bean
  SecurityFilterChain apiSecurity(
      HttpSecurity http, AppProperties props, JsonMapper mapper, JwtDecoder iapJwtDecoder)
      throws Exception {
    var problems = new ProblemSecurityHandlers(mapper);
    http.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .csrf(c -> c.spa().csrfTokenRepository(csrfRepository()))
        .cors(c -> c.disable())
        .httpBasic(b -> b.disable())
        .formLogin(f -> f.disable())
        .logout(l -> l.disable())
        .requestCache(r -> r.disable())
        .exceptionHandling(e -> e.authenticationEntryPoint(problems).accessDeniedHandler(problems))
        .headers(h ->
            h.contentSecurityPolicy(
                    csp -> csp.policyDirectives("default-src 'none'; frame-ancestors 'none'"))
                .referrerPolicy(r -> r.policy(ReferrerPolicy.NO_REFERRER))
                .frameOptions(f -> f.deny())
                .httpStrictTransportSecurity(
                    hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31_536_000)))
        .authorizeHttpRequests(a ->
            a.dispatcherTypeMatchers(DispatcherType.ERROR)
                .permitAll()
                .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**")
                .permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/environments/*/runs")
                .hasAuthority(ROLE_OPERATOR)
                .requestMatchers(HttpMethod.GET, "/api/v1/runs", "/api/v1/runs/*")
                .hasAuthority(ROLE_OPERATOR)
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/me",
                    "/api/v1/project",
                    "/api/v1/environments/*/actions",
                    "/api/v1/environments/*/status")
                .hasAuthority(ROLE_VIEWER)
                .anyRequest()
                .denyAll());

    http.addFilterAfter(new CsrfCookieFilter(), CsrfFilter.class);

    if (props.authMode() == AuthMode.IAP) {
      // Not using oauth2ResourceServer(): it exempts bearer-token requests from CSRF, but the IAP
      // assertion is attached by the load balancer to every browser request (ambient credential).
      var provider = new JwtAuthenticationProvider(iapJwtDecoder);
      provider.setJwtAuthenticationConverter(
          new IapAuthenticationConverter(props.operatorEmailSet()));
      var tokenConverter = new BearerTokenAuthenticationConverter();
      tokenConverter.setBearerTokenResolver(iapTokenResolver());
      var iapFilter =
          new BearerTokenAuthenticationFilter(new ProviderManager(provider), tokenConverter);
      iapFilter.setAuthenticationEntryPoint(problems);
      http.addFilterBefore(iapFilter, AuthorizationFilter.class);
      http.anonymous(an -> an.disable());
    } else {
      // Local development only (guarded in AppProperties): fixed local principal with all roles.
      http.anonymous(an -> an.disable());
      http.addFilterBefore(new LocalDeveloperFilter(), AuthorizationFilter.class);
    }
    return http.build();
  }

  /** SPA cookie repository (JS-readable by design, ADR-0006) restricted to same-site requests. */
  static CookieCsrfTokenRepository csrfRepository() {
    CookieCsrfTokenRepository repo = CookieCsrfTokenRepository.withHttpOnlyFalse();
    repo.setCookieCustomizer(c -> c.sameSite("Strict").path("/"));
    return repo;
  }

  /** Reads the IAP assertion header; the Authorization header is ignored on purpose. */
  static BearerTokenResolver iapTokenResolver() {
    return request -> {
      String token = request.getHeader(IAP_HEADER);
      return token == null || token.isBlank() ? null : token.trim();
    };
  }

  @Bean
  JwtDecoder iapJwtDecoder(AppProperties props) {
    NimbusJwtDecoder decoder =
        NimbusJwtDecoder.withJwkSetUri(props.iap().jwksUri())
            .jwsAlgorithm(SignatureAlgorithm.ES256)
            .build();
    decoder.setJwtValidator(
        IapJwtValidators.create(
            props.iap().issuer(), props.iap().audience(), props.iap().projectNumber()));
    return decoder;
  }

  /** Maps a verified IAP JWT to roles: VIEWER always, OPERATOR for allowlisted emails. */
  static final class IapAuthenticationConverter
      implements Converter<Jwt, AbstractAuthenticationToken> {
    private final Set<String> operators;

    IapAuthenticationConverter(Set<String> operators) {
      this.operators = Set.copyOf(operators);
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
      String email = jwt.getClaimAsString("email");
      String principal = email == null || email.isBlank() ? jwt.getSubject() : email;
      List<GrantedAuthority> authorities = new ArrayList<>();
      authorities.add(new SimpleGrantedAuthority(ROLE_VIEWER));
      if (email != null && operators.contains(email.toLowerCase(Locale.ROOT))) {
        authorities.add(new SimpleGrantedAuthority(ROLE_OPERATOR));
      }
      return new JwtAuthenticationToken(jwt, authorities, principal);
    }
  }
}
