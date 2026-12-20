package com.scenesense.common.error;

import org.springframework.http.HttpStatus;

/**
 * The catalogue of machine-readable error codes returned in the {@code code} field of every error
 * response. Clients branch on these codes, never on messages. Documented in API-SPECIFICATION.md.
 */
public enum ErrorCode {
  VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "Validation failed"),
  MALFORMED_REQUEST(HttpStatus.BAD_REQUEST, "Malformed request"),
  AUTHENTICATION_REQUIRED(HttpStatus.UNAUTHORIZED, "Authentication required"),
  INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Invalid credentials"),
  TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED, "Token expired"),
  TOKEN_INVALID(HttpStatus.UNAUTHORIZED, "Token invalid"),
  ACCESS_DENIED(HttpStatus.FORBIDDEN, "Access denied"),
  RESOURCE_NOT_FOUND(HttpStatus.NOT_FOUND, "Resource not found"),
  METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "Method not allowed"),
  CONFLICT(HttpStatus.CONFLICT, "Conflict"),
  PAYLOAD_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE, "Payload too large"),
  UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Unsupported media type"),
  RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "Too many requests"),
  REGISTRATION_DISABLED(HttpStatus.FORBIDDEN, "Registration disabled"),
  /** The image decoded, but the model declined to describe it. */
  ANALYSIS_REFUSED(HttpStatus.UNPROCESSABLE_CONTENT, "Analysis refused"),
  /** The AI provider answered, but not with valid scene facts. Not the client's fault. */
  ANALYSIS_FAILED(HttpStatus.BAD_GATEWAY, "Analysis failed"),
  /** Scene analysis is not configured, or the AI provider is unreachable or overloaded. */
  ANALYSIS_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Analysis unavailable"),
  ANALYSIS_TIMEOUT(HttpStatus.GATEWAY_TIMEOUT, "Analysis timed out"),
  /** The model declined to answer a question about the guides. */
  ANSWER_REFUSED(HttpStatus.UNPROCESSABLE_CONTENT, "Answer refused"),
  /** The AI provider answered, but not with a valid answer. Not the client's fault. */
  ANSWER_FAILED(HttpStatus.BAD_GATEWAY, "Answer failed"),
  /** Answers are not configured, or the AI provider is unreachable or overloaded. */
  ANSWER_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Answer unavailable"),
  ANSWER_TIMEOUT(HttpStatus.GATEWAY_TIMEOUT, "Answer timed out"),
  SERVICE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Service unavailable"),
  INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Internal error");

  private final HttpStatus status;
  private final String title;

  ErrorCode(HttpStatus status, String title) {
    this.status = status;
    this.title = title;
  }

  public HttpStatus status() {
    return status;
  }

  public String title() {
    return title;
  }

  /** The default code for a status raised by the framework rather than by application code. */
  public static ErrorCode forStatus(int status) {
    return switch (status) {
      case 400 -> MALFORMED_REQUEST;
      case 401 -> AUTHENTICATION_REQUIRED;
      case 403 -> ACCESS_DENIED;
      case 404 -> RESOURCE_NOT_FOUND;
      case 405 -> METHOD_NOT_ALLOWED;
      case 409 -> CONFLICT;
      case 413 -> PAYLOAD_TOO_LARGE;
      case 415 -> UNSUPPORTED_MEDIA_TYPE;
      case 429 -> RATE_LIMITED;
      case 503 -> SERVICE_UNAVAILABLE;
      default -> status >= 500 ? INTERNAL_ERROR : MALFORMED_REQUEST;
    };
  }
}
