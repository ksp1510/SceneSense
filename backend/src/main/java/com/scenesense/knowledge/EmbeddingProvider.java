package com.scenesense.knowledge;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;

/**
 * Turns text into vectors for semantic search (PHASE-6-PLAN K6). The knowledge engine depends on
 * this interface only; the OpenAI implementation lives in the {@code ai} package.
 */
public interface EmbeddingProvider {

  /** False when no provider is configured: search then uses keywords only. */
  boolean available();

  /** One vector per text, in order, for ingestion. Throws {@link EmbeddingException} on failure. */
  Result embed(List<String> texts);

  /** One search query's vector: a short wait and no retries. Throws {@link EmbeddingException}. */
  default Result embedQuery(String text) {
    return embed(List.of(text));
  }

  record Result(
      List<double[]> vectors,
      String provider,
      String model,
      long inputTokens,
      BigDecimal estimatedCostUsd,
      Duration latency,
      int attempts) {}

  class EmbeddingException extends RuntimeException {
    private final int attempts;

    public EmbeddingException(String message, int attempts, Throwable cause) {
      super(message, cause);
      this.attempts = attempts;
    }

    public int attempts() {
      return attempts;
    }
  }

  /** For servers without an OpenAI key. */
  EmbeddingProvider UNAVAILABLE =
      new EmbeddingProvider() {
        @Override
        public boolean available() {
          return false;
        }

        @Override
        public Result embed(List<String> texts) {
          throw new EmbeddingException("Embeddings are not configured", 0, null);
        }
      };
}
