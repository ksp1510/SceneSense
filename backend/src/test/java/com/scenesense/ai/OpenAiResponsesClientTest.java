package com.scenesense.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.scenesense.ai.OpenAiResponsesClient.FailureKind;
import com.scenesense.ai.OpenAiResponsesClient.OpenAiCallException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** Drives the client against a real local HTTP server, so timeouts and retries are real. */
class OpenAiResponsesClientTest {

  private record Reply(int status, String body, String retryAfter, long delayMs) {}

  private final JsonMapper mapper = JsonMapper.builder().build();
  private final Queue<Reply> replies = new ConcurrentLinkedQueue<>();
  private final List<String> authHeaders = new CopyOnWriteArrayList<>();
  private final List<String> requestBodies = new CopyOnWriteArrayList<>();
  private final List<Duration> sleeps = new ArrayList<>();
  private HttpServer server;

  @BeforeEach
  void start() throws IOException {
    server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.createContext("/v1/responses", this::handle);
    server.start();
  }

  @AfterEach
  void stop() {
    server.stop(0);
  }

  private void handle(HttpExchange exchange) throws IOException {
    authHeaders.add(exchange.getRequestHeaders().getFirst("Authorization"));
    requestBodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
    Reply reply = replies.poll();
    if (reply == null) {
      reply = new Reply(500, "{}", null, 0);
    }
    try {
      Thread.sleep(reply.delayMs());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
    byte[] body = reply.body().getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().add("Content-Type", "application/json");
    exchange.getResponseHeaders().add("x-request-id", "req_test");
    if (reply.retryAfter() != null) {
      exchange.getResponseHeaders().add("Retry-After", reply.retryAfter());
    }
    try {
      exchange.sendResponseHeaders(reply.status(), body.length);
      exchange.getResponseBody().write(body);
    } catch (IOException ignored) {
      // The client gave up (read timeout).
    } finally {
      exchange.close();
    }
  }

  private void reply(int status, String body) {
    replies.add(new Reply(status, body, null, 0));
  }

  private static String error(String type, String code) {
    return """
    {"error":{"message":"test error","type":"%s","code":"%s"}}\
    """
        .formatted(type, code);
  }

  private OpenAiResponsesClient client(int maxRetries, Duration readTimeout) {
    return client(
        URI.create("http://127.0.0.1:" + server.getAddress().getPort()), maxRetries, readTimeout);
  }

  private OpenAiResponsesClient client(URI baseUrl, int maxRetries, Duration readTimeout) {
    var properties =
        new OpenAiProperties(
            "sk-test-key",
            "test-model",
            baseUrl,
            Duration.ofSeconds(2),
            readTimeout,
            maxRetries,
            "high",
            4000,
            null,
            null);
    return AiConfig.openAiClient(properties, mapper, Clock.systemUTC(), sleeps::add);
  }

  private OpenAiResponsesClient.Response call(OpenAiResponsesClient client) {
    return client.create(mapper.createObjectNode().put("model", "test-model"));
  }

  @Test
  void returnsTheBodyOfASuccessfulResponse() {
    reply(200, "{\"id\":\"resp_1\",\"status\":\"completed\"}");
    var response = call(client(2, Duration.ofSeconds(5)));
    assertThat(response.body().path("id").asString()).isEqualTo("resp_1");
    assertThat(response.attempts()).isEqualTo(1);
    assertThat(authHeaders).containsExactly("Bearer sk-test-key");
    assertThat(requestBodies.getFirst()).contains("\"model\":\"test-model\"");
    assertThat(sleeps).isEmpty();
  }

  @Test
  void retriesARateLimitHonouringRetryAfter() {
    replies.add(new Reply(429, error("requests", "rate_limit_exceeded"), "2", 0));
    reply(200, "{\"id\":\"resp_2\"}");
    var response = call(client(2, Duration.ofSeconds(5)));
    assertThat(response.attempts()).isEqualTo(2);
    assertThat(sleeps).containsExactly(Duration.ofSeconds(2));
  }

  @Test
  void doesNotRetryExhaustedQuota() {
    reply(429, error("insufficient_quota", "insufficient_quota"));
    assertThatThrownBy(() -> call(client(2, Duration.ofSeconds(5))))
        .isInstanceOfSatisfying(
            OpenAiCallException.class,
            e -> {
              assertThat(e.kind()).isEqualTo(FailureKind.UNAVAILABLE);
              assertThat(e.attempts()).isEqualTo(1);
              assertThat(e.getMessage()).contains("429").contains("req_test");
            });
    assertThat(sleeps).isEmpty();
  }

  @Test
  void givesUpAfterMaxRetriesOnServerErrors() {
    for (int i = 0; i < 5; i++) {
      reply(503, error("server_error", ""));
    }
    assertThatThrownBy(() -> call(client(2, Duration.ofSeconds(5))))
        .isInstanceOfSatisfying(
            OpenAiCallException.class,
            e -> {
              assertThat(e.kind()).isEqualTo(FailureKind.UNAVAILABLE);
              assertThat(e.attempts()).isEqualTo(3);
            });
    assertThat(requestBodies).hasSize(3);
    assertThat(sleeps).hasSize(2);
  }

  @Test
  void reportsARejectedRequestWithoutRetrying() {
    reply(400, error("invalid_request_error", "invalid_json_schema"));
    assertThatThrownBy(() -> call(client(2, Duration.ofSeconds(5))))
        .isInstanceOfSatisfying(
            OpenAiCallException.class,
            e -> {
              assertThat(e.kind()).isEqualTo(FailureKind.REJECTED);
              assertThat(e.attempts()).isEqualTo(1);
            });
  }

  @Test
  void reportsARejectedKey() {
    reply(401, error("invalid_request_error", "invalid_api_key"));
    assertThatThrownBy(() -> call(client(2, Duration.ofSeconds(5))))
        .isInstanceOfSatisfying(
            OpenAiCallException.class,
            e -> assertThat(e.kind()).isEqualTo(FailureKind.UNAUTHORISED));
  }

  @Test
  void anErrorBodyThatIsNotJsonIsStillReported() {
    reply(502, "<html>Bad gateway</html>");
    assertThatThrownBy(() -> call(client(0, Duration.ofSeconds(5))))
        .isInstanceOfSatisfying(
            OpenAiCallException.class,
            e -> {
              assertThat(e.kind()).isEqualTo(FailureKind.UNAVAILABLE);
              assertThat(e.getMessage()).contains("502");
            });
  }

  @Test
  void aReadTimeoutIsNotRetried() {
    replies.add(new Reply(200, "{}", null, 1500));
    assertThatThrownBy(() -> call(client(2, Duration.ofMillis(200))))
        .isInstanceOfSatisfying(
            OpenAiCallException.class,
            e -> {
              assertThat(e.kind()).isEqualTo(FailureKind.TIMEOUT);
              assertThat(e.attempts()).isEqualTo(1);
            });
    assertThat(sleeps).isEmpty();
  }

  @Test
  void connectionFailuresAreRetriedThenReportedUnavailable() {
    URI closed = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
    server.stop(0);
    assertThatThrownBy(() -> call(client(closed, 2, Duration.ofSeconds(5))))
        .isInstanceOfSatisfying(
            OpenAiCallException.class,
            e -> {
              assertThat(e.kind()).isEqualTo(FailureKind.UNAVAILABLE);
              assertThat(e.attempts()).isEqualTo(3);
            });
    assertThat(sleeps).hasSize(2);
  }

  @Test
  void backoffHonoursOnlyShortNumericRetryAfter() {
    assertThat(OpenAiResponsesClient.backoff(1, "0.5")).isEqualTo(Duration.ofMillis(500));
    assertThat(OpenAiResponsesClient.backoff(1, "60"))
        .isBetween(Duration.ofMillis(1000), Duration.ofMillis(1250));
    assertThat(OpenAiResponsesClient.backoff(1, "Wed, 21 Oct 2026 07:28:00 GMT"))
        .isBetween(Duration.ofMillis(1000), Duration.ofMillis(1250));
    assertThat(OpenAiResponsesClient.backoff(3, null))
        .isBetween(Duration.ofMillis(4000), Duration.ofMillis(5000));
    // Capped at 16 s base however many attempts.
    assertThat(OpenAiResponsesClient.backoff(10, null))
        .isBetween(Duration.ofSeconds(16), Duration.ofSeconds(20));
  }
}
