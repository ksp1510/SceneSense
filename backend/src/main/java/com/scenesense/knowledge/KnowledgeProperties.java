package com.scenesense.knowledge;

import com.scenesense.security.RateLimitPolicy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The knowledge base (PHASE-6-PLAN).
 *
 * @param index the classpath index of sources, topics and guides
 * @param ingestOnStartup chunk and embed changed guides when the application starts (§3.2)
 * @param showDrafts offer guides not yet reviewed, labelled as such (K3)
 * @param retriever where vectors are searched (K7); only {@code MEMORY} until step 6d
 * @param maxQueryLength characters in a search query
 * @param maxResults passages returned by a search
 * @param maxChunkCharacters a section longer than this is split at paragraph boundaries (K5)
 * @param minSimilarity cosine similarity below which a passage isn't a semantic match
 * @param searchPerUser searches per user per period (K10)
 * @param maxQuestionLength characters in an Ask SceneSense question
 * @param answerPassages passages an answer is written from (K8)
 * @param askPerUser questions per user per period; each is a paid model call
 */
@Validated
@ConfigurationProperties("scenesense.knowledge")
public record KnowledgeProperties(
    @NotBlank String index,
    boolean ingestOnStartup,
    boolean showDrafts,
    @NotNull Retriever retriever,
    @Min(10) @Max(1000) int maxQueryLength,
    @Min(1) @Max(50) int maxResults,
    @Min(200) @Max(20_000) int maxChunkCharacters,
    @DecimalMin("0") @DecimalMax("1") double minSimilarity,
    @Valid @NotNull RateLimitPolicy searchPerUser,
    @Min(10) @Max(1000) int maxQuestionLength,
    @Min(1) @Max(AnswerProvider.MAX_PASSAGES) int answerPassages,
    @Valid @NotNull RateLimitPolicy askPerUser) {

  public enum Retriever {
    MEMORY,
    ATLAS
  }
}
