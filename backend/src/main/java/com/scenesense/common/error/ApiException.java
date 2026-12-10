package com.scenesense.common.error;

import java.util.List;

/** An application error that maps directly to an error response with a catalogued code. */
public class ApiException extends RuntimeException {

  private final ErrorCode code;
  private final List<FieldError> details;
  private final Long retryAfterSeconds;

  public ApiException(ErrorCode code, String message) {
    this(code, message, List.of(), null);
  }

  public ApiException(
      ErrorCode code, String message, List<FieldError> details, Long retryAfterSeconds) {
    super(message);
    this.code = code;
    this.details = List.copyOf(details);
    this.retryAfterSeconds = retryAfterSeconds;
  }

  public static ApiException validation(String field, String message) {
    return new ApiException(
        ErrorCode.VALIDATION_FAILED,
        "The request contains invalid fields.",
        List.of(new FieldError(field, message)),
        null);
  }

  public ErrorCode code() {
    return code;
  }

  public List<FieldError> details() {
    return details;
  }

  public Long retryAfterSeconds() {
    return retryAfterSeconds;
  }
}
