package com.scenesense.analysis;

import com.scenesense.analysis.scene.SceneFacts;
import java.time.Instant;
import java.util.List;

/**
 * A scene analysis as the API returns it. Camera settings are not part of it yet: they come from
 * the recommendation engine (Phase 5), never from the vision model.
 */
public record SceneAnalysisResponse(
    String id,
    Instant createdAt,
    String schemaVersion,
    SceneFacts facts,
    String additionalContext,
    Image image,
    String note,
    boolean hasThumbnail,
    List<SavedSummary> savedRecommendations) {

  public record Image(int width, int height) {}

  /** A recommendation the user saved for this scene (PHASE-7-PLAN H2), without its snapshot. */
  public record SavedSummary(
      String id,
      Instant createdAt,
      String intent,
      String equipmentLabel,
      String engineVersion,
      boolean favourite,
      boolean hasFeedback) {}

  public static SceneAnalysisResponse from(SceneAnalysis analysis, List<SavedSummary> saved) {
    return new SceneAnalysisResponse(
        analysis.id(),
        analysis.createdAt(),
        analysis.schemaVersion(),
        analysis.facts(),
        analysis.additionalContext(),
        new Image(analysis.image().width(), analysis.image().height()),
        analysis.note(),
        analysis.hasThumbnail(),
        List.copyOf(saved));
  }
}
