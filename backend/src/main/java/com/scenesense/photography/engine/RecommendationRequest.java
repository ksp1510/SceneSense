package com.scenesense.photography.engine;

import com.scenesense.analysis.scene.SceneFacts;
import com.scenesense.photography.equipment.EquipmentProfile;
import com.scenesense.photography.intent.CreativeIntent;

/**
 * @param intent null for the default intent (BALANCED)
 * @param focalLengthMm the focal length the user will shoot at; null to assume the lens's long end
 * @param meterReading null until the user enters their camera's meter reading
 */
public record RecommendationRequest(
    SceneFacts facts,
    EquipmentProfile equipment,
    CreativeIntent intent,
    Double focalLengthMm,
    MeterReading meterReading) {

  public RecommendationRequest {
    if (facts == null || equipment == null) {
      throw new IllegalArgumentException("Scene facts and equipment are required");
    }
    if (focalLengthMm != null && !equipment.lens().covers(focalLengthMm)) {
      throw new IllegalArgumentException(
          "Focal length %s mm is outside the lens's range".formatted(focalLengthMm));
    }
  }
}
