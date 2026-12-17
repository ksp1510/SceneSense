package com.scenesense.photography.intent;

import com.scenesense.photography.intent.Priorities.Priority;
import java.util.List;
import java.util.Map;

/**
 * A creative intent as versioned data (PROJECT-INSTRUCTIONS §4: "Store intent configurations as
 * versioned data"). Loaded from {@code photography/intents/*.json}; every recommendation records
 * the id and version it used.
 *
 * @param shakeMultiplier multiplies the reciprocal hand-holding rule: 2 asks for a shutter speed
 *     twice as fast as 1/(focal length × crop factor)
 * @param allowApertureOpening whether the engine may open the aperture to reach the shutter floor
 *     when only camera shake requires it (subject motion always may)
 * @param prefersTripod whether a tripod is the first answer to a slow shutter speed on a stationary
 *     subject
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
    double shakeMultiplier,
    IsoPolicy iso,
    boolean allowApertureOpening,
    boolean prefersTripod) {

  public enum ApertureStrategy {
    /** The scene's aperture target (heuristics), limited by the lens and diffraction. */
    SCENE_TARGET,
    /** The lens's sweet spot, at least the scene's depth target, limited by diffraction. */
    LENS_SWEET_SPOT
  }

  /** Scene conditions that adjust the weights (Balanced spec §2.2). */
  public enum Condition {
    MOVING_SUBJECT,
    DEPTH_SCENE,
    LOW_LIGHT,
    HIGH_DYNAMIC_RANGE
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

  public IntentProfile {
    if (intentId == null || version < 1 || name == null || name.isBlank()) {
      throw new IllegalArgumentException("An intent needs an id, a version ≥ 1 and a name");
    }
    if (priorities == null || !priorities.sumsToOne()) {
      throw new IllegalArgumentException(
          "%s v%d: priority weights must sum to 1".formatted(intentId, version));
    }
    if (apertureStrategy == null || iso == null) {
      throw new IllegalArgumentException(intentId + ": apertureStrategy and iso are required");
    }
    if (!(shakeMultiplier >= 1 && shakeMultiplier <= 4)) {
      throw new IllegalArgumentException(intentId + ": shakeMultiplier must be 1–4");
    }
    adaptiveRules = adaptiveRules == null ? List.of() : List.copyOf(adaptiveRules);
  }
}
