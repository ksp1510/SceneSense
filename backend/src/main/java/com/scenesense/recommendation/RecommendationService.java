package com.scenesense.recommendation;

import com.scenesense.analysis.SceneAnalysis;
import com.scenesense.analysis.SceneAnalysisService;
import com.scenesense.common.error.ApiException;
import com.scenesense.equipment.EquipmentResolver;
import com.scenesense.equipment.EquipmentService;
import com.scenesense.photography.engine.MeterReading;
import com.scenesense.photography.engine.PhotographyEngine;
import com.scenesense.photography.engine.RecommendationRequest;
import com.scenesense.photography.equipment.EquipmentProfile;
import com.scenesense.photography.intent.CreativeIntent;
import com.scenesense.photography.intent.IntentCatalog;
import com.scenesense.photography.model.Recommendation;
import com.scenesense.recommendation.CreateRecommendationRequest.EquipmentInput;
import org.springframework.stereotype.Service;

/**
 * Runs the photography engine for one of the user's scene analyses. Nothing is stored: the result
 * is deterministic and costs no AI call (PHASE-5-PLAN S4).
 */
@Service
public class RecommendationService {

  private final SceneAnalysisService analyses;
  private final PhotographyEngine engine;
  private final IntentCatalog intents;
  private final EquipmentResolver resolver;
  private final EquipmentService savedEquipment;

  public RecommendationService(
      SceneAnalysisService analyses,
      PhotographyEngine engine,
      IntentCatalog intents,
      EquipmentResolver resolver,
      EquipmentService savedEquipment) {
    this.analyses = analyses;
    this.engine = engine;
    this.intents = intents;
    this.resolver = resolver;
    this.savedEquipment = savedEquipment;
  }

  /** The engine's equipment and how the request named it, for the response. */
  record Equipment(
      EquipmentProfile profile,
      String genericProfileId,
      String savedEquipmentId,
      Integer lensIndex,
      String cameraId,
      String lensId) {}

  public RecommendationResponse recommend(String userId, CreateRecommendationRequest request) {
    CreativeIntent intent = request.intent();
    if (intent != null && !intents.isConfigured(intent)) {
      throw ApiException.validation(
          "intent",
          "This creative intent isn't available yet. Choose Balanced or another listed intent.");
    }
    // Ownership: another user's analysis is "not found".
    SceneAnalysis analysis = analyses.get(userId, request.sceneAnalysisId());

    Equipment chosen = equipment(userId, request.equipment());
    EquipmentProfile equipment = chosen.profile();

    Double focal = request.focalLengthMm();
    if (focal != null && !equipment.lens().covers(focal)) {
      throw ApiException.validation(
          "focalLengthMm", "The focal length must be within the lens's range.");
    }
    MeterReading meter =
        request.meterReading() == null
            ? null
            : MeterReading.of(
                request.meterReading().aperture(),
                request.meterReading().shutterSeconds(),
                request.meterReading().iso());

    Recommendation recommendation =
        engine.recommend(
            new RecommendationRequest(analysis.facts(), equipment, intent, focal, meter));
    return RecommendationResponse.from(analysis.id(), chosen, focal, recommendation);
  }

  /** The equipment the request names (S7); the request has already checked there is one. */
  private Equipment equipment(String userId, EquipmentInput input) {
    String genericId = blankToNull(input.genericProfileId());
    if (genericId != null) {
      return new Equipment(
          resolver.generic(genericId, "equipment.genericProfileId"),
          genericId,
          null,
          null,
          null,
          null);
    }
    String savedId = blankToNull(input.savedEquipmentId());
    if (savedId != null) {
      return new Equipment(
          savedEquipment.resolve(userId, savedId, input.lensIndex()),
          null,
          savedId,
          input.lensIndex() == null ? 0 : input.lensIndex(),
          null,
          null);
    }
    String cameraId = blankToNull(input.cameraId());
    if (cameraId != null) {
      String lensId = blankToNull(input.lensId());
      return new Equipment(
          resolver.catalogue(cameraId, lensId, "equipment"), null, null, null, cameraId, lensId);
    }
    return new Equipment(
        resolver.userEntered(input.camera(), input.lens(), "equipment"),
        null,
        null,
        null,
        null,
        null);
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }
}
