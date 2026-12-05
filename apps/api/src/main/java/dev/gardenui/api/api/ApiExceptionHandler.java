package dev.gardenui.api.api;

import dev.gardenui.api.domain.error.GardenCommandException;
import dev.gardenui.api.domain.error.GardenTimeoutException;
import dev.gardenui.api.domain.error.GardenUnavailableException;
import dev.gardenui.api.domain.error.InvalidActionException;
import dev.gardenui.api.domain.error.RunCapacityException;
import dev.gardenui.api.domain.error.RunConflictException;
import dev.gardenui.api.domain.error.RunNotFoundException;
import dev.gardenui.api.domain.error.UnknownEnvironmentException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Maps every error to RFC 9457 with generic titles; details stay in server logs (I1, A10). */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

  private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

  @ExceptionHandler(UnknownEnvironmentException.class)
  ProblemDetail unknownEnvironment(HttpServletRequest r) {
    return ProblemFactory.create(HttpStatus.NOT_FOUND, "Environment not found", r);
  }

  @ExceptionHandler(RunNotFoundException.class)
  ProblemDetail runNotFound(HttpServletRequest r) {
    return ProblemFactory.create(HttpStatus.NOT_FOUND, "Run not found", r);
  }

  @ExceptionHandler(InvalidActionException.class)
  ProblemDetail invalidAction(InvalidActionException e, HttpServletRequest r) {
    var p = ProblemFactory.create(HttpStatus.UNPROCESSABLE_CONTENT, "Invalid actions", r);
    p.setDetail(e.getMessage()); // messages are fixed strings without user input
    return p;
  }

  @ExceptionHandler(RunConflictException.class)
  ProblemDetail conflict(HttpServletRequest r) {
    return ProblemFactory.create(
        HttpStatus.CONFLICT, "A run is already active in this environment", r);
  }

  @ExceptionHandler(RunCapacityException.class)
  ResponseEntity<ProblemDetail> capacity(HttpServletRequest r) {
    return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
        .header(HttpHeaders.RETRY_AFTER, "30")
        .body(ProblemFactory.create(HttpStatus.TOO_MANY_REQUESTS, "Too many concurrent runs", r));
  }

  @ExceptionHandler(GardenUnavailableException.class)
  ResponseEntity<ProblemDetail> busy(HttpServletRequest r) {
    return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
        .header(HttpHeaders.RETRY_AFTER, "5")
        .body(
            ProblemFactory.create(
                HttpStatus.SERVICE_UNAVAILABLE, "Garden is busy, retry later", r));
  }

  @ExceptionHandler(GardenTimeoutException.class)
  ProblemDetail timeout(HttpServletRequest r) {
    LOG.warn("garden query timed out");
    return ProblemFactory.create(HttpStatus.GATEWAY_TIMEOUT, "Garden did not respond in time", r);
  }

  @ExceptionHandler(GardenCommandException.class)
  ProblemDetail gardenFailed(GardenCommandException e, HttpServletRequest r) {
    LOG.warn("garden command failed, type={}", e.errorType());
    return ProblemFactory.create(HttpStatus.BAD_GATEWAY, "Garden command failed", r);
  }

  @ExceptionHandler(Exception.class)
  ProblemDetail unexpected(Exception e, HttpServletRequest r) {
    LOG.error("unexpected error", e);
    return ProblemFactory.create(HttpStatus.INTERNAL_SERVER_ERROR, "Internal error", r);
  }

  /** Adds the trace id to framework-generated problems (400, 405, 415, ...). */
  @Override
  protected ResponseEntity<Object> handleExceptionInternal(
      Exception ex, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
    ResponseEntity<Object> response =
        super.handleExceptionInternal(ex, body, headers, status, request);
    if (response != null
        && response.getBody() instanceof ProblemDetail p
        && request instanceof ServletWebRequest swr) {
      p.setDetail(null); // framework details can echo input or internals
      ProblemFactory.decorate(p, swr.getRequest());
    }
    return response;
  }
}
