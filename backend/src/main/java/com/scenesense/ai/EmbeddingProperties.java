package com.scenesense.ai;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * OpenAI embeddings for the knowledge base (PHASE-6-PLAN K6). Uses the key and base URL of {@link
 * OpenAiProperties}; the model is configuration only.
 *
 * @param model an OpenAI embedding model
 * @param pricePerMillionUsd optional, for cost estimates; left empty, costs are not estimated
 * @param batchSize texts sent in one request
 * @param queryTimeout how long a search waits for its query's embedding before falling back to
 *     keywords; query embeddings are not retried, so a slow OpenAI never stalls a search for long
 */
@Validated
@ConfigurationProperties("scenesense.ai.embeddings")
public record EmbeddingProperties(
    @NotBlank String model,
    @DecimalMin("0") BigDecimal pricePerMillionUsd,
    @Min(1) @Max(2048) int batchSize,
    @NotNull Duration queryTimeout) {

  /** The cost of embedding this many tokens in USD, or null when no price is configured. */
  public BigDecimal estimate(long inputTokens) {
    if (pricePerMillionUsd == null) {
      return null;
    }
    return pricePerMillionUsd
        .multiply(BigDecimal.valueOf(inputTokens))
        .divide(BigDecimal.valueOf(1_000_000), 6, RoundingMode.HALF_UP);
  }
}
