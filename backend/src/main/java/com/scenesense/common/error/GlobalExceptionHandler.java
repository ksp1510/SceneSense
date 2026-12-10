package com.scenesense.common.error;

import java.util.Comparator;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Maps every exception that reaches Spring MVC to the documented problem-detail format. Stack
 * traces and internal messages are never returned to clients; unexpected errors are logged with the
 * request's trace id instead.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  private final ProblemDetails problemDetails;

  public GlobalExceptionHandler(ProblemDetails problemDetails) {
    this.problemDetails = problemDetails;
  }

  @ExceptionHandler(ApiException.class)
  ResponseEntity<Object> handleApiException(ApiException ex, WebRequest request) {
    ProblemDetail problem =
        problemDetails.create(
            ex.code(), ex.code().status().value(), ex.getMessage(), ex.details(), path(request));
    HttpHeaders headers = new HttpHeaders();
    if (ex.retryAfterSeconds() != null) {
      headers.set(HttpHeaders.RETRY_AFTER, Long.toString(ex.retryAfterSeconds()));
    }
    return ResponseEntity.status(problem.getStatus()).headers(headers).body(problem);
  }

  @ExceptionHandler({AccessDeniedException.class, AuthorizationDeniedException.class})
  ResponseEntity<Object> handleAccessDenied(RuntimeException ex, WebRequest request) {
    return respond(
        ErrorCode.ACCESS_DENIED, "You do not have permission to perform this action.", request);
  }

  @ExceptionHandler(DataAccessResourceFailureException.class)
  ResponseEntity<Object> handleDatabaseUnavailable(
      DataAccessResourceFailureException ex, WebRequest request) {
    log.error("Database unavailable", ex);
    return respond(
        ErrorCode.SERVICE_UNAVAILABLE,
        "The service is temporarily unavailable. Please try again shortly.",
        request);
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<Object> handleUnexpected(Exception ex, WebRequest request) {
    log.error("Unhandled exception", ex);
    return respond(ErrorCode.INTERNAL_ERROR, "An unexpected error occurred.", request);
  }

  @Override
  protected ResponseEntity<Object> handleMethodArgumentNotValid(
      MethodArgumentNotValidException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    List<FieldError> details =
        ex.getBindingResult().getFieldErrors().stream()
            .map(e -> new FieldError(e.getField(), e.getDefaultMessage()))
            .sorted(Comparator.comparing(FieldError::field).thenComparing(FieldError::message))
            .toList();
    return validationFailed(details, request);
  }

  @Override
  protected ResponseEntity<Object> handleHandlerMethodValidationException(
      HandlerMethodValidationException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    List<FieldError> details =
        ex.getParameterValidationResults().stream()
            .flatMap(r ->
                r.getResolvableErrors().stream()
                    .map(e ->
                        new FieldError(
                            r.getMethodParameter().getParameterName(), e.getDefaultMessage())))
            .toList();
    return validationFailed(details, request);
  }

  @Override
  protected ResponseEntity<Object> handleHttpMessageNotReadable(
      HttpMessageNotReadableException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    if (hasCause(ex, PayloadTooLargeException.class)) {
      return respond(
          ErrorCode.PAYLOAD_TOO_LARGE, "The request body exceeds the allowed size.", request);
    }
    return respond(
        ErrorCode.MALFORMED_REQUEST, "The request body could not be read as valid JSON.", request);
  }

  /** Enriches every problem detail produced by the base class with the SceneSense members. */
  @Override
  protected ResponseEntity<Object> handleExceptionInternal(
      Exception ex,
      Object body,
      HttpHeaders headers,
      HttpStatusCode statusCode,
      WebRequest request) {
    ProblemDetail problem =
        body instanceof ProblemDetail pd ? pd : ProblemDetail.forStatus(statusCode);
    if (problem.getProperties() == null || !problem.getProperties().containsKey("code")) {
      ErrorCode code = ErrorCode.forStatus(statusCode.value());
      ProblemDetail rebuilt =
          problemDetails.create(
              code, statusCode.value(), safeDetail(problem, code), List.of(), path(request));
      problem = rebuilt;
    }
    if (statusCode.is5xxServerError()) {
      log.error("Request failed with status {}", statusCode.value(), ex);
    }
    return super.handleExceptionInternal(ex, problem, headers, statusCode, request);
  }

  private ResponseEntity<Object> validationFailed(List<FieldError> details, WebRequest request) {
    ProblemDetail problem =
        problemDetails.create(
            ErrorCode.VALIDATION_FAILED,
            400,
            "The request contains invalid fields.",
            details,
            path(request));
    return ResponseEntity.status(400).body(problem);
  }

  private ResponseEntity<Object> respond(ErrorCode code, String detail, WebRequest request) {
    ProblemDetail problem = problemDetails.create(code, detail, path(request));
    return ResponseEntity.status(problem.getStatus()).body(problem);
  }

  /** Framework details are safe for 4xx (e.g. "Method 'GET' is not supported"); never for 5xx. */
  private static String safeDetail(ProblemDetail problem, ErrorCode code) {
    if (problem.getStatus() >= 500 || problem.getDetail() == null) {
      return code == ErrorCode.INTERNAL_ERROR ? "An unexpected error occurred." : code.title();
    }
    return problem.getDetail();
  }

  private static boolean hasCause(Throwable ex, Class<? extends Throwable> type) {
    for (Throwable t = ex; t != null; t = t.getCause()) {
      if (type.isInstance(t)) {
        return true;
      }
    }
    return false;
  }

  private static String path(WebRequest request) {
    return request instanceof ServletWebRequest swr ? swr.getRequest().getRequestURI() : null;
  }
}
