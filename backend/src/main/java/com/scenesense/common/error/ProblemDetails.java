package com.scenesense.common.error;

import com.scenesense.common.web.TraceIds;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;

/**
 * Builds the single error format used by every error path (controllers, Spring MVC, and Spring
 * Security filters): an RFC 9457 problem detail extended with {@code code}, {@code timestamp},
 * {@code details} and {@code traceId}.
 */
@Component
public class ProblemDetails {

  public static final String TYPE_PREFIX = "https://scenesense.app/problems/";

  private final Clock clock;

  public ProblemDetails(Clock clock) {
    this.clock = clock;
  }

  public ProblemDetail create(
      ErrorCode code, int status, String detail, List<FieldError> details, String instance) {
    ProblemDetail problem = ProblemDetail.forStatus(status);
    problem.setType(URI.create(TYPE_PREFIX + code.name().toLowerCase().replace('_', '-')));
    problem.setTitle(code.title());
    problem.setDetail(detail);
    if (instance != null) {
      problem.setInstance(URI.create(instance));
    }
    enrich(problem, code, details);
    return problem;
  }

  public ProblemDetail create(ErrorCode code, String detail, String instance) {
    return create(code, code.status().value(), detail, List.of(), instance);
  }

  /** Adds the SceneSense extension members to a problem detail. */
  public void enrich(ProblemDetail problem, ErrorCode code, List<FieldError> details) {
    problem.setProperty("code", code.name());
    problem.setProperty("timestamp", Instant.now(clock).toString());
    problem.setProperty("details", details);
    problem.setProperty("traceId", TraceIds.current());
  }

  /**
   * A plain map in the documented member order. Used where the response is written outside Spring
   * MVC's message converters (security filters), so the JSON shape does not depend on Jackson
   * mix-ins.
   */
  public static Map<String, Object> toMap(ProblemDetail problem) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("type", problem.getType().toString());
    body.put("title", problem.getTitle());
    body.put("status", problem.getStatus());
    body.put("detail", problem.getDetail());
    if (problem.getInstance() != null) {
      body.put("instance", problem.getInstance().toString());
    }
    if (problem.getProperties() != null) {
      body.putAll(problem.getProperties());
    }
    return body;
  }
}
