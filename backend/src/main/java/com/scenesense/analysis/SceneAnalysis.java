package com.scenesense.analysis;

import com.scenesense.analysis.scene.SceneFacts;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * A completed scene analysis. The image itself is never stored (PROJECT-INSTRUCTIONS §9); only its
 * dimensions and size are kept. Indexes are declared in {@code IndexInitializer}.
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
    String providerResponseId) {

  public record ImageInfo(String mimeType, int width, int height, long bytes) {}
}
