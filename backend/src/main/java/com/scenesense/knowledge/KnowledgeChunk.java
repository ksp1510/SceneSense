package com.scenesense.knowledge;

import java.time.Instant;
import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * One searchable passage: a guide section, or part of a long one (PHASE-6-PLAN §3.2).
 *
 * @param id {@code slug#anchor#n}, stable across ingestions
 * @param contentHash SHA-256 of heading and text; a changed hash means a new embedding
 * @param embedding null until embedded, or when embeddings aren't configured
 */
@Document("knowledge_chunks")
public record KnowledgeChunk(
    @Id String id,
    String sourceId,
    String guideSlug,
    int guideVersion,
    String heading,
    String anchor,
    String text,
    Tags tags,
    Guide.Status status,
    String contentHash,
    double[] embedding,
    String embeddingModel,
    Instant ingestedAt) {

  public record Tags(
      List<String> topics,
      List<String> settings,
      List<String> intents,
      List<String> scenes,
      List<String> challenges) {}

  KnowledgeChunk withEmbedding(double[] vector, String model) {
    return new KnowledgeChunk(
        id,
        sourceId,
        guideSlug,
        guideVersion,
        heading,
        anchor,
        text,
        tags,
        status,
        contentHash,
        vector,
        model,
        ingestedAt);
  }
}
