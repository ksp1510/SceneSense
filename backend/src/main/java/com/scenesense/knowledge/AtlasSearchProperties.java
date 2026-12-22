package com.scenesense.knowledge;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Atlas Vector Search and Atlas Search for the knowledge base (PHASE-6-PLAN K7, step 6d). Used only
 * when {@code KNOWLEDGE_RETRIEVER=atlas}.
 *
 * @param vectorIndex the vector index on {@code knowledge_chunks.embedding}
 * @param textIndex the full-text index on heading and text
 * @param dimensions the embedding model's vector length; 1,536 for text-embedding-3-small. A
 *     different model needs the vector index rebuilt with its length.
 * @param numCandidates nearest neighbours Atlas considers before returning the best
 * @param manageIndexes create missing indexes at startup from {@code knowledge/atlas/*.json};
 *     existing indexes are never changed
 */
@Validated
@ConfigurationProperties("scenesense.knowledge.atlas")
public record AtlasSearchProperties(
    @NotBlank String vectorIndex,
    @NotBlank String textIndex,
    @Min(1) @Max(8192) int dimensions,
    @Min(10) @Max(10_000) int numCandidates,
    boolean manageIndexes) {}
