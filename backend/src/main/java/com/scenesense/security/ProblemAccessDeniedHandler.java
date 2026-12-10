package com.scenesense.security;

import com.scenesense.common.error.ErrorCode;
import com.scenesense.common.error.ProblemDetailWriter;
import com.scenesense.common.error.ProblemDetails;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

@Component
public class ProblemAccessDeniedHandler implements AccessDeniedHandler {

  private final ProblemDetails problemDetails;
  private final ProblemDetailWriter writer;

  public ProblemAccessDeniedHandler(ProblemDetails problemDetails, ProblemDetailWriter writer) {
    this.problemDetails = problemDetails;
    this.writer = writer;
  }

  @Override
  public void handle(
      HttpServletRequest request, HttpServletResponse response, AccessDeniedException ex)
      throws IOException {
    writer.write(
        response,
        problemDetails.create(
            ErrorCode.ACCESS_DENIED,
            "You do not have permission to perform this action.",
            request.getRequestURI()));
  }
}
