package com.scenesense.analysis;

import java.math.BigDecimal;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * One AI request and what it cost, kept whether or not it succeeded (PROJECT-INSTRUCTIONS §7, usage
 * and cost tracking). Token counts are zero when the provider never answered.
 *
 * @param estimatedCostUsd from configured prices; null when prices aren't configured
 * @param analysisId the stored analysis, for successful requests
 */
@Document("ai_usage")
public record AiUsageRecord(
    @Id String id,
    String userId,
    Operation operation,
    Outcome outcome,
    String provider,
    String model,
    long inputTokens,
    long outputTokens,
    BigDecimal estimatedCostUsd,
    long latencyMs,
    int attempts,
    String analysisId,
    Instant createdAt) {

  public enum Operation {
    SCENE_ANALYSIS,
    /** Knowledge base embeddings: ingestion (no user) or a search query (the searching user). */
    EMBEDDING,
    /** An Ask SceneSense answer written from guide passages (PHASE-6-PLAN K8). */
    KNOWLEDGE_ANSWER
  }

  public enum Outcome {
    SUCCESS,
    REFUSED,
    INCOMPLETE,
    INVALID_OUTPUT,
    TIMEOUT,
    UNAVAILABLE
  }
}
