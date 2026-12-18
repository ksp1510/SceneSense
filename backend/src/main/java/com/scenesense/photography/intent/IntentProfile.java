package com.scenesense.photography.intent;

import com.scenesense.analysis.scene.SceneFacts.Motion;
import com.scenesense.photography.equipment.ExposureMode;
import com.scenesense.photography.equipment.FocusArea;
import com.scenesense.photography.equipment.FocusMode;
import com.scenesense.photography.intent.Priorities.Priority;
import java.util.List;
import java.util.Map;

/**
 * A creative intent as versioned data (PROJECT-INSTRUCTIONS §4: "Store intent configurations as
 * versioned data"). Loaded from {@code photography/intents/*.json}; every recommendation records
 * the id and version it used. The behaviour each field selects is specified in
 * docs/CREATIVE-INTENTS.md §2.
 *
 * @param apertureTarget the intent's own f-numbers; required for {@link
 *     ApertureStrategy#INTENT_TARGET}, null otherwise
 * @param apertureReason why the intent chooses its aperture; required unless the scene or the lens
 *     decides it ({@link ApertureStrategy#SCENE_TARGET}, {@link ApertureStrategy#LENS_SWEET_SPOT})
 * @param shakeMultiplier multiplies the reciprocal hand-holding rule: 2 asks for a shutter speed
 *     twice as fast as 1/(focal length × crop factor)
 * @param motionFloorMultiplier multiplies the speed the subject's movement needs: 2 is one stop
 *     faster than the heuristics' value. 1 leaves it unchanged
 * @param assumedMinimumMotion plan for at least this much movement whatever the scene analysis
 *     reports; null to use the reported movement
 * @param iso ISO ceilings
 * @param allowApertureOpening whether the engine may open the aperture to reach the shutter floor
 *     when only camera shake requires it (subject motion always may)
 * @param prefersTripod whether a tripod is the first answer to a slow shutter speed on a stationary
 *     subject
 * @param preferences the exposure mode, focus mode and focus areas the intent tries first; the
 *     camera's capabilities still decide
 * @param whenTooBright what to keep when the light exceeds what ISO and the camera can absorb
 * @param blurTargets the slow shutter speeds that show movement as blur; non-null makes this a blur
 *     intent, whose subject sets a target rather than a floor
 * @param sceneFit the scenes the intent is meant for, and the notice when the scene isn't one; null
 *     when the intent suits any scene
 * @param advice notices always added to the equipment advice
 */
public record IntentProfile(
    CreativeIntent intentId,
    int version,
    String name,
    String description,
    boolean isDefault,
    Priorities priorities,
    List<AdaptiveRule> adaptiveRules,
    ApertureStrategy apertureStrategy,
    ApertureTarget apertureTarget,
    String apertureReason,
    double shakeMultiplier,
    double motionFloorMultiplier,
    Motion assumedMinimumMotion,
    IsoPolicy iso,
    boolean allowApertureOpening,
    boolean prefersTripod,
    Preferences preferences,
    WhenTooBright whenTooBright,
    BlurTargets blurTargets,
    SceneFit sceneFit,
    List<IntentAdvice> advice) {

  public enum ApertureStrategy {
    /** The scene's aperture target (heuristics), limited by the lens and diffraction. */
    SCENE_TARGET,
    /** The lens's sweet spot, at least the scene's depth target, limited by diffraction. */
    LENS_SWEET_SPOT,
    /** The lens's widest aperture at the focal length. */
    WIDE_OPEN,
    /** The intent's own f-number ({@link ApertureTarget}), limited by the lens and diffraction. */
    INTENT_TARGET
  }

  /** Scene conditions that adjust the weights (Balanced spec §2.2). */
  public enum Condition {
    MOVING_SUBJECT,
    DEPTH_SCENE,
    LOW_LIGHT,
    HIGH_DYNAMIC_RANGE
  }

  /** What the engine keeps when there is more light than ISO and the camera can absorb. */
  public enum WhenTooBright {
    /** Narrow the aperture, then report what's left (Balanced, Maximum sharpness). */
    STOP_DOWN,
    /** Keep the intent's aperture and recommend an ND filter for the excess. */
    KEEP_APERTURE,
    /** Keep the blur target's shutter speed: narrow the aperture, then an ND filter. */
    KEEP_SHUTTER
  }

  /** Scene properties a {@link SceneFit} can name. */
  public enum FitCondition {
    /** A landscape, cityscape or architecture scene. */
    LANDSCAPE_SCENE,
    /** A person or people, or a portrait or group scene. */
    PERSON_SUBJECT,
    /** An animal or bird, or a wildlife or pet scene. */
    ANIMAL_SUBJECT,
    /** The light is low (Balanced spec's low-light rule). */
    LOW_LIGHT,
    /** The scene analysis reports movement. */
    MOVING_SUBJECT,
    /** The subject is near enough for background blur, and the scene isn't a landscape. */
    NEAR_SUBJECT
  }

  public record AdaptiveRule(Condition condition, Map<Priority, Double> multiply, String reason) {
    public AdaptiveRule {
      if (condition == null || multiply == null || multiply.isEmpty()) {
        throw new IllegalArgumentException("An adaptive rule needs a condition and multipliers");
      }
      if (multiply.values().stream().anyMatch(m -> m == null || m <= 0)) {
        throw new IllegalArgumentException("Multipliers must be positive");
      }
      multiply = Map.copyOf(multiply);
    }
  }

  /** ISO ceilings, in stops above the camera's base ISO. The highest applicable ceiling is used. */
  public record IsoPolicy(
      int ceilingStops, int movingSubjectCeilingStops, int lowLightCeilingStops) {
    public IsoPolicy {
      if (ceilingStops < 0 || movingSubjectCeilingStops < 0 || lowLightCeilingStops < 0) {
        throw new IllegalArgumentException("ISO ceilings must not be negative");
      }
    }
  }

  /**
   * The intent's own f-numbers.
   *
   * @param fNumber the default
   * @param largeSensorFNumber for full frame and larger (crop factor ≤ 1), where the same depth
   *     needs a narrower aperture; null to use {@code fNumber}
   * @param groupFNumber for a group of people; null to use {@code fNumber}
   */
  public record ApertureTarget(double fNumber, Double largeSensorFNumber, Double groupFNumber) {
    public ApertureTarget {
      for (Double f : new Double[] {fNumber, largeSensorFNumber, groupFNumber}) {
        if (f != null && !(f >= 0.8 && f <= 45)) {
          throw new IllegalArgumentException("Aperture targets must be f/0.8–f/45");
        }
      }
    }
  }

  /** Intent overrides for the mode and focus choices; null or empty to use the scene's choice. */
  public record Preferences(
      ExposureMode exposureMode, FocusMode focusMode, List<FocusArea> focusAreas) {
    public Preferences {
      focusAreas = focusAreas == null ? List.of() : List.copyOf(focusAreas);
    }

    public static final Preferences NONE = new Preferences(null, null, List.of());
  }

  /** A target shutter speed with its reason. */
  public record BlurTarget(double seconds, String reason) {
    public BlurTarget {
      if (!(seconds > 0 && seconds <= 30) || reason == null || reason.isBlank()) {
        throw new IllegalArgumentException("A blur target needs 0–30 s and a reason");
      }
    }
  }

  /**
   * Blur targets by what moves.
   *
   * @param panning a moving person, animal or vehicle, followed with the camera
   * @param flowing water, wind, crowds: anything else that moves
   * @param nightLights moving lights at night (traffic, a night sky)
   */
  public record BlurTargets(BlurTarget panning, BlurTarget flowing, BlurTarget nightLights) {
    public BlurTargets {
      if (panning == null || flowing == null || nightLights == null) {
        throw new IllegalArgumentException("Blur targets need panning, flowing and nightLights");
      }
    }
  }

  /** The intent suits the scene when any condition holds; otherwise the notice is shown. */
  public record SceneFit(List<FitCondition> anyOf, String notice) {
    public SceneFit {
      if (anyOf == null || anyOf.isEmpty() || notice == null || notice.isBlank()) {
        throw new IllegalArgumentException("A scene fit needs conditions and a notice");
      }
      anyOf = List.copyOf(anyOf);
    }
  }

  /** A notice the intent always adds to the equipment advice. */
  public record IntentAdvice(String code, String message) {
    public IntentAdvice {
      if (code == null || code.isBlank() || message == null || message.isBlank()) {
        throw new IllegalArgumentException("Intent advice needs a code and a message");
      }
    }
  }

  public IntentProfile {
    if (intentId == null || version < 1 || name == null || name.isBlank()) {
      throw new IllegalArgumentException("An intent needs an id, a version ≥ 1 and a name");
    }
    if (priorities == null || !priorities.sumsToOne()) {
      throw new IllegalArgumentException(
          "%s v%d: priority weights must sum to 1".formatted(intentId, version));
    }
    if (apertureStrategy == null || iso == null || whenTooBright == null) {
      throw new IllegalArgumentException(
          intentId + ": apertureStrategy, iso and whenTooBright are required");
    }
    if ((apertureStrategy == ApertureStrategy.INTENT_TARGET) != (apertureTarget != null)) {
      throw new IllegalArgumentException(
          intentId + ": apertureTarget is required with INTENT_TARGET, and only with it");
    }
    boolean intentChoosesAperture =
        apertureStrategy == ApertureStrategy.INTENT_TARGET
            || apertureStrategy == ApertureStrategy.WIDE_OPEN;
    if (intentChoosesAperture && (apertureReason == null || apertureReason.isBlank())) {
      throw new IllegalArgumentException(intentId + ": apertureReason is required");
    }
    if (!(shakeMultiplier >= 1 && shakeMultiplier <= 4)) {
      throw new IllegalArgumentException(intentId + ": shakeMultiplier must be 1–4");
    }
    if (!(motionFloorMultiplier >= 1 && motionFloorMultiplier <= 4)) {
      throw new IllegalArgumentException(intentId + ": motionFloorMultiplier must be 1–4");
    }
    if (assumedMinimumMotion == Motion.UNKNOWN) {
      throw new IllegalArgumentException(intentId + ": assumedMinimumMotion can't be UNKNOWN");
    }
    if ((whenTooBright == WhenTooBright.KEEP_SHUTTER) != (blurTargets != null)) {
      throw new IllegalArgumentException(
          intentId + ": a blur intent keeps its shutter speed (KEEP_SHUTTER), and only it does");
    }
    adaptiveRules = adaptiveRules == null ? List.of() : List.copyOf(adaptiveRules);
    preferences = preferences == null ? Preferences.NONE : preferences;
    advice = advice == null ? List.of() : List.copyOf(advice);
  }

  public boolean blurIntent() {
    return blurTargets != null;
  }
}
