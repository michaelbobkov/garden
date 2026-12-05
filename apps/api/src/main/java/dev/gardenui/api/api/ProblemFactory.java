package dev.gardenui.api.api;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.MDC;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

/** Builds RFC 9457 problem details with a trace id and no internal details (threat I1). */
public final class ProblemFactory {

  private ProblemFactory() {}

  public static ProblemDetail create(
      HttpStatusCode status, String title, HttpServletRequest request) {
    ProblemDetail p = ProblemDetail.forStatus(status);
    p.setTitle(title);
    decorate(p, request);
    return p;
  }

  public static void decorate(ProblemDetail p, HttpServletRequest request) {
    Object traceId =
        request == null
            ? MDC.get(RequestIdFilter.MDC_KEY)
            : request.getAttribute(RequestIdFilter.ATTRIBUTE);
    if (traceId != null) {
      p.setProperty("traceId", traceId.toString());
    }
    if (request != null) {
      p.setInstance(java.net.URI.create(request.getRequestURI()));
    }
  }
}
