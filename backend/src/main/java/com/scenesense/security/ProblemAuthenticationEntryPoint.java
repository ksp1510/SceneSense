package com.scenesense.security;

import com.scenesense.common.error.ErrorCode;
import com.scenesense.common.error.ProblemDetailWriter;
import com.scenesense.common.error.ProblemDetails;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

/**
 * Returns 401 problem details. Distinguishes a missing token ({@code AUTHENTICATION_REQUIRED}), an
 * expired token ({@code TOKEN_EXPIRED}, which the client answers with a refresh) and any other bad
 * token ({@code TOKEN_INVALID}).
 */
@Component
public class ProblemAuthenticationEntryPoint implements AuthenticationEntryPoint {

  private final ProblemDetails problemDetails;
  private final ProblemDetailWriter writer;

  public ProblemAuthenticationEntryPoint(
      ProblemDetails problemDetails, ProblemDetailWriter writer) {
    this.problemDetails = problemDetails;
    this.writer = writer;
  }

  @Override
  public void commence(
      HttpServletRequest request, HttpServletResponse response, AuthenticationException ex)
      throws IOException {
    ErrorCode code;
    String detail;
    if (isExpired(ex)) {
      code = ErrorCode.TOKEN_EXPIRED;
      detail = "The access token has expired.";
      response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer error=\"invalid_token\"");
    } else if (ex instanceof InvalidBearerTokenException) {
      code = ErrorCode.TOKEN_INVALID;
      detail = "The access token is invalid.";
      response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer error=\"invalid_token\"");
    } else {
      code = ErrorCode.AUTHENTICATION_REQUIRED;
      detail = "Sign in to access this resource.";
      response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
    }
    writer.write(response, problemDetails.create(code, detail, request.getRequestURI()));
  }

  private static boolean isExpired(Throwable ex) {
    for (Throwable t = ex; t != null; t = t.getCause()) {
      if (t instanceof JwtValidationException jve) {
        return jve.getErrors().stream()
            .anyMatch(e -> JwtConfig.TOKEN_EXPIRED_ERROR.equals(e.getErrorCode()));
      }
    }
    return false;
  }
}
