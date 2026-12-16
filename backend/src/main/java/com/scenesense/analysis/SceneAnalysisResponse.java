package com.scenesense.analysis;

import com.scenesense.analysis.scene.SceneFacts;
import java.time.Instant;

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
    Image image) {

  public record Image(int width, int height) {}

  static SceneAnalysisResponse from(SceneAnalysis analysis) {
    return new SceneAnalysisResponse(
        analysis.id(),
        analysis.createdAt(),
        analysis.schemaVersion(),
        analysis.facts(),
        analysis.additionalContext(),
        new Image(analysis.image().width(), analysis.image().height()));
  }
}
