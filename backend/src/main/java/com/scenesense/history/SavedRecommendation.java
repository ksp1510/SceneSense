package com.scenesense.history;

import java.time.Instant;
import java.util.Map;
import java.util.Set;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * A recommendation the user chose to keep (PHASE-7-PLAN H2): what was asked and the response as it
 * was shown. Both are stored as plain documents, so a later change to the API's types can't alter
 * or break what the user saved.
 *
 * @param request the recommendation request as sent
 * @param response the recommendation as the engine produced it when saved
 * @param equipmentLabel camera and lens names, for lists that don't load the snapshot
 * @param intentVersion boxed, like the other fields, so partial reads (lists) can leave it out
 */
@Document("saved_recommendations")
public record SavedRecommendation(
    @Id String id,
    String userId,
    String sceneAnalysisId,
    Map<String, Object> request,
    Map<String, Object> response,
    String intent,
    String engineVersion,
    Integer intentVersion,
    Integer heuristicsVersion,
    String equipmentLabel,
    boolean favourite,
    Feedback feedback,
    Instant createdAt,
    Instant updatedAt) {

  /** How it turned out (PHASE-7-PLAN H8). Stored only; it never changes recommendations. */
  public record Feedback(Set<FeedbackOutcome> outcomes, String comment, Instant updatedAt) {}
}
