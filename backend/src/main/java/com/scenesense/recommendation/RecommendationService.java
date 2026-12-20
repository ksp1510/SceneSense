package com.scenesense.recommendation;

import com.scenesense.analysis.SceneAnalysis;
import com.scenesense.analysis.SceneAnalysisService;
import com.scenesense.catalogue.CatalogueProperties;
import com.scenesense.common.error.ApiException;
import com.scenesense.equipment.EquipmentResolver;
import com.scenesense.equipment.EquipmentService;
import com.scenesense.knowledge.LearnMoreLinker;
import com.scenesense.photography.catalogue.Catalogue;
import com.scenesense.photography.catalogue.ManufacturerNames.NamedSetting;
import com.scenesense.photography.engine.MeterReading;
import com.scenesense.photography.engine.PhotographyEngine;
import com.scenesense.photography.engine.RecommendationRequest;
import com.scenesense.photography.equipment.EquipmentProfile;
import com.scenesense.photography.intent.CreativeIntent;
import com.scenesense.photography.intent.IntentCatalog;
import com.scenesense.photography.model.Recommendation;
import com.scenesense.photography.model.SettingRecommendation;
import com.scenesense.recommendation.CreateRecommendationRequest.EquipmentInput;
import java.util.List;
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
  private final Catalogue catalogue;
  private final boolean showUnverified;
  private final LearnMoreLinker linker;

  public RecommendationService(
      SceneAnalysisService analyses,
      PhotographyEngine engine,
      IntentCatalog intents,
      EquipmentResolver resolver,
      EquipmentService savedEquipment,
      Catalogue catalogue,
      CatalogueProperties catalogueProperties,
      LearnMoreLinker linker) {
    this.analyses = analyses;
    this.engine = engine;
    this.intents = intents;
    this.resolver = resolver;
    this.savedEquipment = savedEquipment;
    this.catalogue = catalogue;
    this.showUnverified = catalogueProperties.showUnverified();
    this.linker = linker;
  }

  /** The engine's equipment and how the request named it, for the response. */
  record Equipment(
      EquipmentProfile profile,
      String genericProfileId,
      String savedEquipmentId,
      Integer lensIndex,
      String cameraId,
      String lensId,
      String catalogueCameraId) {}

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
    String scene = analysis.facts().sceneCategory().name();
    List<String> challenges = analysis.facts().challenges().stream().map(Enum::name).toList();
    String chosenIntent = recommendation.intent().name();
    return RecommendationResponse.from(
        analysis.id(),
        chosen,
        focal,
        recommendation,
        s -> manufacturerTerm(chosen, s),
        s -> learnMore(s, chosenIntent, scene, challenges));
  }

  /** Guide sections about the setting, from the guides' tags (PHASE-6-PLAN K9). */
  private List<RecommendationResponse.LearnMoreDto> learnMore(
      SettingRecommendation setting, String intent, String scene, List<String> challenges) {
    return linker.links(setting.setting().name(), intent, scene, challenges).stream()
        .map(l ->
            new RecommendationResponse.LearnMoreDto(
                l.guideSlug(), l.guideTitle(), l.anchor(), l.heading(), l.status().name()))
        .toList();
  }

  /**
   * The manufacturer's own name for a setting's value on a catalogue camera (PHASE-4-PLAN §15).
   * Added after the engine runs: the engine stays manufacturer-neutral.
   */
  private RecommendationResponse.ManufacturerTermDto manufacturerTerm(
      Equipment chosen, SettingRecommendation setting) {
    if (chosen.catalogueCameraId() == null || setting.code() == null) {
      return null;
    }
    NamedSetting named =
        switch (setting.setting()) {
          case SHOOTING_MODE -> NamedSetting.SHOOTING_MODE;
          case FOCUS_MODE -> NamedSetting.FOCUS_MODE;
          case METERING -> NamedSetting.METERING;
          default -> null;
        };
    if (named == null) {
      return null;
    }
    return catalogue
        .localName(chosen.catalogueCameraId(), named, setting.code(), showUnverified)
        .map(n ->
            new RecommendationResponse.ManufacturerTermDto(
                n.name(),
                n.source().url(),
                n.source().title(),
                n.verified() ? "VERIFIED" : "UNVERIFIED"))
        .orElse(null);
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
          null,
          null);
    }
    String savedId = blankToNull(input.savedEquipmentId());
    if (savedId != null) {
      EquipmentService.ResolvedKit kit = savedEquipment.resolve(userId, savedId, input.lensIndex());
      return new Equipment(
          kit.profile(),
          null,
          savedId,
          input.lensIndex() == null ? 0 : input.lensIndex(),
          null,
          null,
          kit.cameraCatalogueId());
    }
    String cameraId = blankToNull(input.cameraId());
    if (cameraId != null) {
      String lensId = blankToNull(input.lensId());
      return new Equipment(
          resolver.catalogue(cameraId, lensId, "equipment"),
          null,
          null,
          null,
          cameraId,
          lensId,
          cameraId);
    }
    return new Equipment(
        resolver.userEntered(input.camera(), input.lens(), "equipment"),
        null,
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
