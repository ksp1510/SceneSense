package com.scenesense.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.scenesense.knowledge.EmbeddingProvider.EmbeddingException;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** Against a local HTTP server standing in for OpenAI; the replies are mock data. */
class OpenAiEmbeddingProviderTest {

  private final JsonMapper mapper = JsonMapper.builder().build();
  private final Queue<String[]> replies = new ConcurrentLinkedQueue<>();
  private final List<String> requests = new CopyOnWriteArrayList<>();
  private HttpServer server;

  @BeforeEach
  void start() throws IOException {
    server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.createContext(
        "/v1/embeddings",
        exchange -> {
          requests.add(
              new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
          String[] reply = replies.poll();
          if (reply == null) {
            reply = new String[] {"500", "{}", "0"};
          }
          try {
            Thread.sleep(Long.parseLong(reply[2]));
          } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
          }
          byte[] body = reply[1].getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "application/json");
          try {
            exchange.sendResponseHeaders(Integer.parseInt(reply[0]), body.length);
            exchange.getResponseBody().write(body);
          } catch (IOException ignored) {
            // The client gave up.
          } finally {
            exchange.close();
          }
        });
    server.start();
  }

  @AfterEach
  void stop() {
    server.stop(0);
  }

  private void reply(int status, String body) {
    replies.add(new String[] {String.valueOf(status), body, "0"});
  }

  private OpenAiEmbeddingProvider provider() {
    var properties =
        new OpenAiProperties(
            "sk-test-key",
            "test-model",
            URI.create("http://127.0.0.1:" + server.getAddress().getPort()),
            Duration.ofSeconds(2),
            Duration.ofSeconds(5),
            1,
            "high",
            4000,
            null,
            null);
    var queryProperties =
        new OpenAiProperties(
            "sk-test-key",
            "test-model",
            properties.baseUrl(),
            Duration.ofSeconds(2),
            Duration.ofMillis(300),
            0,
            "high",
            4000,
            null,
            null);
    var embeddings =
        new EmbeddingProperties(
            "test-embedding-model", new BigDecimal("0.02"), 100, Duration.ofMillis(300));
    return new OpenAiEmbeddingProvider(
        AiConfig.openAiClient(properties, mapper, Clock.systemUTC(), d -> {}),
        AiConfig.openAiClient(queryProperties, mapper, Clock.systemUTC(), d -> {}),
        embeddings,
        mapper);
  }

  @Test
  void returnsVectorsInInputOrderWithUsage() {
    reply(
        200,
        """
        {"model":"test-embedding-model","data":[
          {"index":1,"embedding":[0.0,1.0]},
          {"index":0,"embedding":[1.0,0.0]}],
         "usage":{"prompt_tokens":1000000}}\
        """);
    var result = provider().embed(List.of("first", "second"));
    assertThat(result.vectors().get(0)).containsExactly(1.0, 0.0);
    assertThat(result.vectors().get(1)).containsExactly(0.0, 1.0);
    assertThat(result.inputTokens()).isEqualTo(1_000_000);
    assertThat(result.estimatedCostUsd()).isEqualByComparingTo("0.02");
    assertThat(result.model()).isEqualTo("test-embedding-model");
    assertThat(requests.getFirst())
        .contains("\"model\":\"test-embedding-model\"")
        .contains("\"input\":[\"first\",\"second\"]");
  }

  @Test
  void refusesMalformedReplies() {
    reply(200, "{\"data\":[{\"index\":0,\"embedding\":[1.0]}]}");
    assertThatThrownBy(() -> provider().embed(List.of("a", "b")))
        .isInstanceOf(EmbeddingException.class)
        .hasMessageContaining("1 embeddings for 2 texts");
    reply(200, "{\"data\":[{\"index\":0,\"embedding\":[1.0]},{\"index\":0,\"embedding\":[1.0]}]}");
    assertThatThrownBy(() -> provider().embed(List.of("a", "b"))).hasMessageContaining("malformed");
    reply(200, "{\"data\":[{\"index\":5,\"embedding\":[1.0]}]}");
    assertThatThrownBy(() -> provider().embed(List.of("a"))).hasMessageContaining("malformed");
    reply(
        200,
        "{\"data\":[{\"index\":0,\"embedding\":[1.0]},{\"index\":1,\"embedding\":[1.0,2.0]}]}");
    assertThatThrownBy(() -> provider().embed(List.of("a", "b")))
        .hasMessageContaining("different sizes");
  }

  @Test
  void passesOnFailuresAfterRetrying() {
    reply(401, "{\"error\":{\"message\":\"bad key\",\"type\":\"invalid_request_error\"}}");
    assertThatThrownBy(() -> provider().embed(List.of("a")))
        .isInstanceOfSatisfying(
            EmbeddingException.class, e -> assertThat(e.attempts()).isEqualTo(1));
    reply(503, "{}");
    reply(503, "{}");
    assertThatThrownBy(() -> provider().embed(List.of("a")))
        .isInstanceOfSatisfying(
            EmbeddingException.class, e -> assertThat(e.attempts()).isEqualTo(2));
  }

  @Test
  void queryEmbeddingsGiveUpQuicklyWithoutRetrying() {
    replies.add(new String[] {"503", "{}", "0"});
    assertThatThrownBy(() -> provider().embedQuery("a"))
        .isInstanceOfSatisfying(
            EmbeddingException.class, e -> assertThat(e.attempts()).isEqualTo(1));
    replies.add(new String[] {"200", "{\"data\":[{\"index\":0,\"embedding\":[1.0]}]}", "2000"});
    long started = System.nanoTime();
    assertThatThrownBy(() -> provider().embedQuery("a")).isInstanceOf(EmbeddingException.class);
    assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofMillis(1500));
  }
}
