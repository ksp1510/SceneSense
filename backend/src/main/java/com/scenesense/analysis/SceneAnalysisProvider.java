package com.scenesense.analysis;

import com.scenesense.analysis.scene.SceneFacts;
import java.math.BigDecimal;
import java.time.Duration;

/**
 * Visual intelligence (PROJECT-INSTRUCTIONS §3A): turns a frame into {@link SceneFacts}. The OpenAI
 * implementation lives in {@code com.scenesense.ai}; this interface keeps the rest of the system
 * independent of the provider.
 */
public interface SceneAnalysisProvider {

  /**
   * Describes the scene in the image.
   *
   * @param additionalContext the photographer's optional description, untrusted; may be null
   * @throws SceneAnalysisException when no valid facts could be obtained
   */
  Result analyse(SceneImage image, String additionalContext);

  /** A validated image ready to send. The bytes are never stored. */
  record SceneImage(byte[] bytes, String mimeType, int width, int height) {}

  record Result(SceneFacts facts, Call call) {}

  /**
   * What one provider call cost, for usage tracking. Present on failures too when the provider
   * answered, because a failed answer can still consume tokens.
   *
   * @param model the model the provider reports having used, which may be a dated snapshot of the
   *     configured one
   * @param attempts HTTP attempts made, including retries
   * @param estimatedCostUsd from configured prices; null when prices aren't configured
   */
  record Call(
      String provider,
      String model,
      String responseId,
      long inputTokens,
      long outputTokens,
      Duration latency,
      int attempts,
      BigDecimal estimatedCostUsd) {}
}
