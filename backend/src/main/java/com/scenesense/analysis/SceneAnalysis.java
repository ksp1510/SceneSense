package com.scenesense.analysis;

import com.scenesense.analysis.scene.SceneFacts;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * A completed scene analysis. The captured frame is never stored (PROJECT-INSTRUCTIONS §9); only
 * its dimensions and size are kept, plus a small thumbnail when the user asked to keep one for this
 * analysis (PHASE-7-PLAN H4). Indexes are declared in {@code IndexInitializer}.
 *
 * @param model the model the provider reports having used
 * @param promptVersion see {@link com.scenesense.analysis.scene.SceneFactsVersions}
 */
@Document("scene_analyses")
public record SceneAnalysis(
    @Id String id,
    String userId,
    Instant createdAt,
    SceneFacts facts,
    String additionalContext,
    ImageInfo image,
    String provider,
    String model,
    String promptVersion,
    String schemaVersion,
    String providerResponseId,
    String note,
    Thumbnail thumbnail,
    Instant updatedAt) {

  public record ImageInfo(String mimeType, int width, int height, long bytes) {}

  /** A thumbnail kept with the user's consent; {@code data} is left out of list queries. */
  public record Thumbnail(String mimeType, int width, int height, long bytes, byte[] data) {}

  public boolean hasThumbnail() {
    return thumbnail != null;
  }
}
