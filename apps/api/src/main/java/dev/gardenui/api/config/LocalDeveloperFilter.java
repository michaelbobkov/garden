package dev.gardenui.api.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * {@code APP_AUTH_MODE=none} (allowed only with {@code APP_ENVIRONMENT=local}, see {@link
 * AppProperties}): every request is the fixed principal {@code local-developer} with both roles. An
 * authenticated token is used instead of Spring's anonymous one so controllers receive it.
 */
final class LocalDeveloperFilter extends OncePerRequestFilter {

  static final String PRINCIPAL = "local-developer";

  private final SecurityContextHolderStrategy contexts =
      SecurityContextHolder.getContextHolderStrategy();

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    SecurityContext context = contexts.createEmptyContext();
    context.setAuthentication(
        UsernamePasswordAuthenticationToken.authenticated(
            PRINCIPAL,
            null,
            AuthorityUtils.createAuthorityList(
                SecurityConfig.ROLE_VIEWER, SecurityConfig.ROLE_OPERATOR)));
    contexts.setContext(context);
    try {
      chain.doFilter(request, response);
    } finally {
      contexts.clearContext();
    }
  }
}
