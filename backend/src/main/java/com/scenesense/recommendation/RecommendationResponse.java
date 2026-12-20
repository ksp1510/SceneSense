package com.scenesense.recommendation;

import com.scenesense.photography.equipment.CameraSpec;
import com.scenesense.photography.equipment.EquipmentProfile;
import com.scenesense.photography.equipment.LensSpec;
import com.scenesense.photography.model.Alternative;
import com.scenesense.photography.model.EvidenceSource;
import com.scenesense.photography.model.Explanation;
import com.scenesense.photography.model.MeteredExposure;
import com.scenesense.photography.model.Notice;
import com.scenesense.photography.model.Recommendation;
import com.scenesense.photography.model.SettingRecommendation;
import com.scenesense.photography.model.ShutterFloor;
import java.util.List;
import java.util.function.Function;

/**
 * The engine's recommendation as sent to clients. Mapped field by field, so the engine's types can
 * change without changing the API (API-SPECIFICATION.md).
 */
public record RecommendationResponse(
    String sceneAnalysisId,
    String engineVersion,
    String intent,
    int intentVersion,
    int heuristicsVersion,
    EquipmentUsed equipment,
    List<SettingDto> settings,
    ShutterFloorDto shutterFloor,
    ShutterTargetDto shutterTarget,
    MeteredExposureDto meteredExposure,
    List<NoticeDto> warnings,
    List<NoticeDto> assumptions,
    List<NoticeDto> equipmentAdvice,
    List<AlternativeDto> alternatives) {

  /** The equipment the recommendation was calculated for, and where its values came from. */
  public record EquipmentUsed(
      String genericProfileId,
      String savedEquipmentId,
      Integer lensIndex,
      String cameraId,
      String lensId,
      String cameraName,
      String cameraSource,
      String lensName,
      String lensSource,
      Double focalLengthMm) {}

  /**
   * One setting. {@code value} is null when the status is {@code REQUIRES_METERING}: the value
   * needs the user's meter reading (ADR-0005).
   */
  public record SettingDto(
      String setting,
      String status,
      List<String> evidence,
      String value,
      String display,
      String minimum,
      String maximum,
      ExplanationDto explanation,
      ManufacturerTermDto manufacturerTerm,
      List<LearnMoreDto> learnMore) {}

  /**
   * A guide section about this setting, chosen from the guides' tags (PHASE-6-PLAN K9). Up to two;
   * empty when none is tagged. {@code status} is {@code DRAFT} for a guide not yet reviewed.
   */
  public record LearnMoreDto(
      String guideSlug, String guideTitle, String anchor, String heading, String status) {}

  /**
   * The camera manufacturer's own name for the value, e.g. "Av" for aperture priority on a Canon
   * body (PHASE-4-PLAN §15). Null for generic and user-entered cameras and where no name is known.
   */
  public record ManufacturerTermDto(
      String name, String sourceUrl, String sourceTitle, String verification) {}

  public record ExplanationDto(
      String reason, String expectedResult, String tradeOffs, String adjustment) {}

  public record ShutterFloorDto(
      String value,
      String display,
      String cause,
      boolean handheldOnly,
      String tripodLimit,
      String explanation) {}

  /** A blur intent's target shutter speed: a guideline, never the shutter speed itself. */
  public record ShutterTargetDto(String value, String display, String kind, String explanation) {}

  public record MeteredExposureDto(String aperture, String shutter, String iso, double ev100) {}

  public record NoticeDto(String code, String message) {}

  public record AlternativeDto(
      String code, String title, String settings, String tradeOff, Double score) {}

  static RecommendationResponse from(
      String sceneAnalysisId,
      RecommendationService.Equipment used,
      Double focalLengthMm,
      Recommendation r,
      Function<SettingRecommendation, ManufacturerTermDto> terms,
      Function<SettingRecommendation, List<LearnMoreDto>> learnMore) {
    EquipmentProfile equipment = used.profile();
    CameraSpec camera = equipment.camera();
    LensSpec lens = equipment.lens();
    return new RecommendationResponse(
        sceneAnalysisId,
        r.engineVersion(),
        r.intent().name(),
        r.intentVersion(),
        r.heuristicsVersion(),
        new EquipmentUsed(
            used.genericProfileId(),
            used.savedEquipmentId(),
            used.lensIndex(),
            used.cameraId(),
            used.lensId(),
            camera.name(),
            camera.source().name(),
            lens.name(),
            lens.source().name(),
            focalLengthMm),
        r.settings().stream().map(s -> setting(s, terms.apply(s), learnMore.apply(s))).toList(),
        shutterFloor(r.shutterFloor()),
        r.shutterTarget() == null
            ? null
            : new ShutterTargetDto(
                r.shutterTarget().code(),
                r.shutterTarget().display(),
                r.shutterTarget().kind().name(),
                r.shutterTarget().explanation()),
        metered(r.meteredExposure()),
        notices(r.warnings()),
        notices(r.assumptions()),
        notices(r.equipmentAdvice()),
        r.alternatives().stream().map(RecommendationResponse::alternative).toList());
  }

  private static SettingDto setting(
      SettingRecommendation s, ManufacturerTermDto term, List<LearnMoreDto> learnMore) {
    Explanation e = s.explanation();
    return new SettingDto(
        s.setting().name(),
        s.status().name(),
        s.evidence().stream().map(EvidenceSource::name).toList(),
        s.code(),
        s.display(),
        s.minimum(),
        s.maximum(),
        new ExplanationDto(e.reason(), e.expectedResult(), e.tradeOffs(), e.adjustment()),
        term,
        learnMore);
  }

  private static ShutterFloorDto shutterFloor(ShutterFloor f) {
    return f == null
        ? null
        : new ShutterFloorDto(
            f.code(),
            f.display(),
            f.cause().name(),
            f.handheldOnly(),
            f.tripodLimit(),
            f.explanation());
  }

  private static MeteredExposureDto metered(MeteredExposure m) {
    return m == null ? null : new MeteredExposureDto(m.aperture(), m.shutter(), m.iso(), m.ev100());
  }

  private static List<NoticeDto> notices(List<Notice> notices) {
    return notices.stream().map(n -> new NoticeDto(n.code(), n.message())).toList();
  }

  private static AlternativeDto alternative(Alternative a) {
    return new AlternativeDto(a.code(), a.title(), a.settings(), a.tradeOff(), a.score());
  }
}
