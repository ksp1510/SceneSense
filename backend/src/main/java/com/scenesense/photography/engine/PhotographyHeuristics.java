package com.scenesense.photography.engine;

import com.scenesense.analysis.scene.SceneFacts.Motion;
import com.scenesense.analysis.scene.SceneFacts.SceneCategory;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Rules of thumb the engine relies on, as versioned data ({@code photography/heuristics.v1.json}).
 * They are starting points recorded with their reasons, not equipment specifications or physical
 * constants, and they are separate from equipment data so either can change alone.
 */
public record PhotographyHeuristics(
    int version,
    Map<Motion, Seconds> motionShutter,
    Seconds stationaryLivingSubjectShutter,
    StarTrails starTrails,
    Seconds fastBirdShutter,
    StabilisationCredit stabilisation,
    Diffraction diffraction,
    SweetSpot sweetSpot,
    Map<SceneCategory, ApertureTarget> sceneApertureTargets) {

  /** A shutter speed with the reason for it. */
  public record Seconds(double seconds, String reason) {
    public Seconds {
      if (!(seconds > 0 && seconds < 60)) {
        throw new IllegalArgumentException("A shutter heuristic must be between 0 and 60 s");
      }
      requireReason(reason);
    }
  }

  /** Longest exposure before stars trail: {@code fullFrameRule} ÷ (focal length × crop factor). */
  public record StarTrails(double fullFrameRule, String reason) {
    public StarTrails {
      if (!(fullFrameRule >= 100 && fullFrameRule <= 1000)) {
        throw new IllegalArgumentException("Star-trail rule is out of range");
      }
      requireReason(reason);
    }

    public double maximumSeconds(double focalLengthMm, double cropFactor) {
      return fullFrameRule / (focalLengthMm * cropFactor);
    }
  }

  public record StabilisationCredit(
      double defaultCreditStops, double maximumCreditStops, String reason) {
    public StabilisationCredit {
      if (defaultCreditStops < 0
          || maximumCreditStops < defaultCreditStops
          || maximumCreditStops > 6) {
        throw new IllegalArgumentException("Stabilisation credit is out of range");
      }
      requireReason(reason);
    }
  }

  /**
   * @param fullFrameSofteningAperture divided by the crop factor for other formats
   */
  public record Diffraction(double fullFrameSofteningAperture, String reason) {
    public Diffraction {
      if (!(fullFrameSofteningAperture >= 8 && fullFrameSofteningAperture <= 32)) {
        throw new IllegalArgumentException("Diffraction aperture is out of range");
      }
      requireReason(reason);
    }
  }

  /**
   * @param movingSubjectStopsBelowMaximum a smaller offset for a fast subject, where shutter speed
   *     matters more than the last bit of lens sharpness
   */
  public record SweetSpot(
      double stopsBelowMaximum, double movingSubjectStopsBelowMaximum, String reason) {
    public SweetSpot {
      if (stopsBelowMaximum < 0
          || stopsBelowMaximum > 4
          || movingSubjectStopsBelowMaximum < 0
          || movingSubjectStopsBelowMaximum > stopsBelowMaximum) {
        throw new IllegalArgumentException("Sweet spot offset is out of range");
      }
      requireReason(reason);
    }
  }

  /** Either an f-number or the lens's maximum aperture ("wide open"). */
  public record ApertureTarget(Double fNumber, boolean wideOpen, String reason) {
    public ApertureTarget {
      if (wideOpen == (fNumber != null)) {
        throw new IllegalArgumentException("Give either fNumber or wideOpen, not both");
      }
      if (fNumber != null && !(fNumber >= 1 && fNumber <= 32)) {
        throw new IllegalArgumentException("Aperture target is out of range");
      }
      requireReason(reason);
    }
  }

  private static final Set<Motion> MOVING =
      EnumSet.of(Motion.SLOW, Motion.MODERATE, Motion.FAST, Motion.UNPREDICTABLE);

  public PhotographyHeuristics {
    if (version < 1) {
      throw new IllegalArgumentException("version must be ≥ 1");
    }
    if (motionShutter == null || !motionShutter.keySet().containsAll(MOVING)) {
      throw new IllegalArgumentException(
          "motionShutter needs SLOW, MODERATE, FAST and UNPREDICTABLE");
    }
    if (sceneApertureTargets == null
        || !sceneApertureTargets.keySet().containsAll(EnumSet.allOf(SceneCategory.class))) {
      throw new IllegalArgumentException("sceneApertureTargets needs every scene category");
    }
    if (fastBirdShutter == null
        || stationaryLivingSubjectShutter == null
        || starTrails == null
        || stabilisation == null
        || diffraction == null
        || sweetSpot == null) {
      throw new IllegalArgumentException("Every heuristic is required");
    }
    motionShutter = Map.copyOf(motionShutter);
    sceneApertureTargets = Map.copyOf(sceneApertureTargets);
  }

  private static void requireReason(String reason) {
    if (reason == null || reason.isBlank()) {
      throw new IllegalArgumentException("Every heuristic needs a reason");
    }
  }
}
