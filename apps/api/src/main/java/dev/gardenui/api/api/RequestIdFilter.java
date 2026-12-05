package dev.gardenui.api.api;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Correlates logs and error responses: reuses the Google trace id from {@code
 * X-Cloud-Trace-Context} when well-formed, otherwise generates one.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFilter extends OncePerRequestFilter {

  public static final String MDC_KEY = "traceId";
  public static final String ATTRIBUTE = RequestIdFilter.class.getName() + ".traceId";
  private static final Pattern GOOGLE_TRACE = Pattern.compile("^([0-9a-f]{32})(/.*)?$");

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String incoming = request.getHeader("X-Cloud-Trace-Context");
    var m = incoming == null ? null : GOOGLE_TRACE.matcher(incoming);
    String traceId =
        m != null && m.matches() ? m.group(1) : UUID.randomUUID().toString().replace("-", "");
    request.setAttribute(ATTRIBUTE, traceId);
    response.setHeader("X-Request-Id", traceId);
    MDC.put(MDC_KEY, traceId);
    try {
      chain.doFilter(request, response);
    } finally {
      MDC.remove(MDC_KEY);
    }
  }
}
