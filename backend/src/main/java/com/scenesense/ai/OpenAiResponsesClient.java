package com.scenesense.ai;

import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpTimeoutException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ThreadLocalRandom;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Sends one request to the OpenAI API, with retries for transient failures: the Responses API
 * ({@code POST /v1/responses}) for scene analysis and the Embeddings API ({@code POST
 * /v1/embeddings}) for the knowledge base. Knows HTTP and OpenAI's error format, nothing about
 * scenes or knowledge.
 *
 * <p>Retried: 429 rate limits (except exhausted quota), 500/502/503/504, and connection failures.
 * Not retried: read timeouts (another full wait would double the user's wait) and other 4xx
 * responses. The request body (which contains the image) and headers (which contain the key) are
 * never logged.
 */
public class OpenAiResponsesClient {

  private static final Logger log = LoggerFactory.getLogger(OpenAiResponsesClient.class);
  private static final Duration MAX_RETRY_AFTER = Duration.ofSeconds(10);

  /** Pauses between attempts. Replaced in tests. */
  @FunctionalInterface
  public interface Sleeper {
    void sleep(Duration duration) throws InterruptedException;
  }

  public enum FailureKind {
    /** Retries exhausted, overloaded, out of quota, or not found (wrong model). */
    UNAVAILABLE,
    /** The key was rejected (401/403). An operator problem, reported to users as unavailable. */
    UNAUTHORISED,
    TIMEOUT,
    /** 400 or 422: OpenAI rejected the request itself (schema, image or parameters). */
    REJECTED
  }

  public static class OpenAiCallException extends RuntimeException {
    private final FailureKind kind;
    private final int attempts;

    OpenAiCallException(FailureKind kind, String message, int attempts, Throwable cause) {
      super(message, cause);
      this.kind = kind;
      this.attempts = attempts;
    }

    public FailureKind kind() {
      return kind;
    }

    public int attempts() {
      return attempts;
    }
  }

  /** A successful (2xx) response. */
  public record Response(JsonNode body, Duration latency, int attempts) {}

  private record Raw(int status, String retryAfter, String requestId, byte[] body) {}

  private final RestClient restClient;
  private final JsonMapper jsonMapper;
  private final int maxRetries;
  private final Sleeper sleeper;
  private final Clock clock;

  public OpenAiResponsesClient(
      RestClient restClient, JsonMapper jsonMapper, int maxRetries, Sleeper sleeper, Clock clock) {
    this.restClient = restClient;
    this.jsonMapper = jsonMapper;
    this.maxRetries = maxRetries;
    this.sleeper = sleeper;
    this.clock = clock;
  }

  /** {@code POST /v1/responses}. */
  public Response create(JsonNode request) {
    return post("/v1/responses", request);
  }

  /** {@code POST} to another OpenAI endpoint, such as {@code /v1/embeddings}. */
  public Response post(String path, JsonNode request) {
    byte[] payload = jsonMapper.writeValueAsBytes(request);
    Instant started = clock.instant();
    int attempt = 0;
    while (true) {
      attempt++;
      Raw raw;
      try {
        raw = send(path, payload);
      } catch (ResourceAccessException e) {
        if (isReadTimeout(e)) {
          throw new OpenAiCallException(
              FailureKind.TIMEOUT, "OpenAI did not answer in time", attempt, e);
        }
        if (attempt <= maxRetries) {
          log.warn("OpenAI connection failed (attempt {}); retrying: {}", attempt, e.getMessage());
          pause(backoff(attempt, null), attempt);
          continue;
        }
        throw new OpenAiCallException(
            FailureKind.UNAVAILABLE, "OpenAI could not be reached", attempt, e);
      }

      if (raw.status() >= 200 && raw.status() < 300) {
        return new Response(
            jsonMapper.readTree(raw.body()), Duration.between(started, clock.instant()), attempt);
      }

      JsonNode error = errorOf(raw.body());
      String code = error.path("code").asString("");
      String summary =
          "OpenAI returned %d (type=%s, code=%s, request=%s): %s"
              .formatted(
                  raw.status(),
                  error.path("type").asString(""),
                  code,
                  raw.requestId(),
                  error.path("message").asString(""));

      boolean retryable =
          (raw.status() == 429 && !"insufficient_quota".equals(code))
              || raw.status() == 500
              || raw.status() == 502
              || raw.status() == 503
              || raw.status() == 504;
      if (retryable && attempt <= maxRetries) {
        log.warn("{}; retrying (attempt {})", summary, attempt);
        pause(backoff(attempt, raw.retryAfter()), attempt);
        continue;
      }

      FailureKind kind =
          switch (raw.status()) {
            case 400, 422 -> FailureKind.REJECTED;
            case 401, 403 -> FailureKind.UNAUTHORISED;
            default -> FailureKind.UNAVAILABLE;
          };
      log.error(summary);
      throw new OpenAiCallException(kind, summary, attempt, null);
    }
  }

  private Raw send(String path, byte[] payload) {
    return restClient
        .post()
        .uri(path)
        .contentType(MediaType.APPLICATION_JSON)
        .accept(MediaType.APPLICATION_JSON)
        .body(payload)
        .exchange(
            (request, response) ->
                new Raw(
                    response.getStatusCode().value(),
                    response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER),
                    response.getHeaders().getFirst("x-request-id"),
                    response.getBody().readAllBytes()),
            false);
  }

  private JsonNode errorOf(byte[] body) {
    try {
      return jsonMapper.readTree(body).path("error");
    } catch (RuntimeException e) {
      return jsonMapper.createObjectNode();
    }
  }

  /** Honours a short Retry-After; otherwise 1 s, 2 s, 4 s… with jitter. */
  static Duration backoff(int attempt, String retryAfter) {
    if (retryAfter != null) {
      try {
        Duration requested = Duration.ofMillis((long) (Double.parseDouble(retryAfter) * 1000));
        if (!requested.isNegative() && requested.compareTo(MAX_RETRY_AFTER) <= 0) {
          return requested;
        }
      } catch (NumberFormatException ignored) {
        // An HTTP date or junk: fall back to exponential backoff.
      }
    }
    long base = 1000L << Math.min(attempt - 1, 4);
    return Duration.ofMillis(base + ThreadLocalRandom.current().nextLong(base / 4 + 1));
  }

  private void pause(Duration duration, int attempt) {
    try {
      sleeper.sleep(duration);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new OpenAiCallException(
          FailureKind.UNAVAILABLE, "Interrupted while waiting to retry", attempt, e);
    }
  }

  private static boolean isReadTimeout(Throwable e) {
    for (Throwable t = e; t != null; t = t.getCause()) {
      if (t instanceof HttpConnectTimeoutException) {
        return false;
      }
      if (t instanceof HttpTimeoutException || t instanceof java.net.SocketTimeoutException) {
        return true;
      }
    }
    return false;
  }
}
