package com.scenesense.recommendation;

import com.scenesense.analysis.SceneAnalysis;
import com.scenesense.analysis.SceneAnalysisService;
import com.scenesense.common.error.ApiException;
import com.scenesense.photography.engine.MeterReading;
import com.scenesense.photography.engine.PhotographyEngine;
import com.scenesense.photography.engine.RecommendationRequest;
import com.scenesense.photography.equipment.CameraSpec;
import com.scenesense.photography.equipment.EquipmentProfile;
import com.scenesense.photography.equipment.FocusArea;
import com.scenesense.photography.equipment.GenericEquipment;
import com.scenesense.photography.equipment.GenericProfile;
import com.scenesense.photography.equipment.LensSpec;
import com.scenesense.photography.equipment.MeteringMode;
import com.scenesense.photography.equipment.SpecSource;
import com.scenesense.photography.equipment.Stabilisation;
import com.scenesense.photography.intent.CreativeIntent;
import com.scenesense.photography.intent.IntentCatalog;
import com.scenesense.photography.model.Recommendation;
import com.scenesense.recommendation.CreateRecommendationRequest.CameraInput;
import com.scenesense.recommendation.CreateRecommendationRequest.EquipmentInput;
import com.scenesense.recommendation.CreateRecommendationRequest.LensInput;
import com.scenesense.recommendation.CreateRecommendationRequest.StabilisationInput;
import java.util.EnumSet;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Runs the photography engine for one of the user's scene analyses. Nothing is stored: the result
 * is deterministic and costs no AI call (PHASE-5-PLAN S4).
 */
@Service
public class RecommendationService {

  static final String USER_CAMERA_NAME = "Your camera";
  static final String USER_LENS_NAME = "Your lens";
  private static final String UNSPECIFIED_MOUNT = "Not specified";

  private final SceneAnalysisService analyses;
  private final PhotographyEngine engine;
  private final IntentCatalog intents;
  private final GenericEquipment generic;

  public RecommendationService(
      SceneAnalysisService analyses,
      PhotographyEngine engine,
      IntentCatalog intents,
      GenericEquipment generic) {
    this.analyses = analyses;
    this.engine = engine;
    this.intents = intents;
    this.generic = generic;
  }

  public RecommendationResponse recommend(String userId, CreateRecommendationRequest request) {
    CreativeIntent intent = request.intent();
    if (intent != null && !intents.isConfigured(intent)) {
      throw ApiException.validation(
          "intent",
          "This creative intent isn't available yet. Choose Balanced or another listed intent.");
    }
    // Ownership: another user's analysis is "not found".
    SceneAnalysis analysis = analyses.get(userId, request.sceneAnalysisId());

    EquipmentInput input = request.equipment();
    String genericId = blankToNull(input.genericProfileId());
    EquipmentProfile equipment =
        genericId != null ? genericProfile(genericId).equipment() : userEquipment(input);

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
    return RecommendationResponse.from(analysis.id(), genericId, equipment, focal, recommendation);
  }

  private GenericProfile genericProfile(String id) {
    return generic
        .profile(id)
        .orElseThrow(() ->
            ApiException.validation(
                "equipment.genericProfileId", "Unknown generic equipment profile."));
  }

  /**
   * The user's own camera and lens. Capabilities start from the generic base, plus what the user
   * says their camera has.
   */
  private EquipmentProfile userEquipment(EquipmentInput input) {
    CameraInput c = input.camera();
    LensInput l = input.lens();
    GenericEquipment.Capabilities base = generic.baseCapabilities();

    Set<FocusArea> areas = EnumSet.copyOf(base.focusAreas());
    if (CameraInput.has(c.faceEyeDetection())) {
      areas.add(FocusArea.FACE_EYE_DETECTION);
    }
    if (CameraInput.has(c.animalDetection())) {
      areas.add(FocusArea.ANIMAL_DETECTION);
    }
    if (CameraInput.has(c.tracking())) {
      areas.add(FocusArea.TRACKING);
    }
    Set<MeteringMode> metering = EnumSet.copyOf(base.meteringModes());
    if (CameraInput.has(c.spotMetering())) {
      metering.add(MeteringMode.SPOT);
    }

    try {
      CameraSpec camera =
          new CameraSpec(
              nameOr(c.name(), USER_CAMERA_NAME),
              SpecSource.USER_INPUT,
              c.sensorFormat(),
              c.cropFactor(),
              UNSPECIFIED_MOUNT,
              c.isoMinimum(),
              c.isoMaximum(),
              c.slowestShutterSeconds(),
              c.fastestShutterSeconds(),
              base.exposureModes(),
              base.focusModes(),
              areas,
              metering,
              stabilisation(c.stabilisation()),
              base.supportsRaw(),
              base.supportsBracketing() || CameraInput.has(c.bracketing()));
      LensSpec lens =
          new LensSpec(
              nameOr(l.name(), USER_LENS_NAME),
              SpecSource.USER_INPUT,
              UNSPECIFIED_MOUNT,
              l.focalLengthMinimumMm(),
              l.focalLengthMaximumMm(),
              l.maximumApertureWide(),
              l.maximumApertureTele(),
              l.minimumAperture(),
              stabilisation(l.stabilisation()));
      return new EquipmentProfile(camera, lens);
    } catch (IllegalArgumentException e) {
      // The request's own checks cover these; this is a safety net, not the normal path.
      throw ApiException.validation("equipment", "The equipment values aren't consistent.");
    }
  }

  private static Stabilisation stabilisation(StabilisationInput input) {
    return input == null ? Stabilisation.UNKNOWN : input.toStabilisation();
  }

  private static String nameOr(String name, String fallback) {
    String trimmed = blankToNull(name);
    return trimmed == null ? fallback : trimmed;
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }
}
