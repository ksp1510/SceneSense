package com.scenesense.photography.intent;

import java.util.Map;

/**
 * The five priorities of an intent (Balanced spec §2.2), as weights that sum to 1. They rank
 * candidate settings; they are heuristics, not physical constants.
 */
public record Priorities(
    double subjectSharpness,
    double exposurePreservation,
    double depthOfField,
    double noiseControl,
    double naturalColor) {

  public enum Priority {
    SUBJECT_SHARPNESS,
    EXPOSURE_PRESERVATION,
    DEPTH_OF_FIELD,
    NOISE_CONTROL,
    NATURAL_COLOR
  }

  private static final double TOLERANCE = 1e-6;

  public Priorities {
    for (double weight :
        new double[] {
          subjectSharpness, exposurePreservation, depthOfField, noiseControl, naturalColor
        }) {
      if (weight < 0 || Double.isNaN(weight)) {
        throw new IllegalArgumentException("Priority weights must not be negative");
      }
    }
  }

  public double sum() {
    return subjectSharpness + exposurePreservation + depthOfField + noiseControl + naturalColor;
  }

  public boolean sumsToOne() {
    return Math.abs(sum() - 1.0) < TOLERANCE;
  }

  public double weight(Priority priority) {
    return switch (priority) {
      case SUBJECT_SHARPNESS -> subjectSharpness;
      case EXPOSURE_PRESERVATION -> exposurePreservation;
      case DEPTH_OF_FIELD -> depthOfField;
      case NOISE_CONTROL -> noiseControl;
      case NATURAL_COLOR -> naturalColor;
    };
  }

  /** Multiplies the named weights and renormalises so they sum to 1 again. */
  public Priorities adjusted(Map<Priority, Double> multipliers) {
    double s = subjectSharpness * multipliers.getOrDefault(Priority.SUBJECT_SHARPNESS, 1.0);
    double e = exposurePreservation * multipliers.getOrDefault(Priority.EXPOSURE_PRESERVATION, 1.0);
    double d = depthOfField * multipliers.getOrDefault(Priority.DEPTH_OF_FIELD, 1.0);
    double n = noiseControl * multipliers.getOrDefault(Priority.NOISE_CONTROL, 1.0);
    double c = naturalColor * multipliers.getOrDefault(Priority.NATURAL_COLOR, 1.0);
    double total = s + e + d + n + c;
    return new Priorities(s / total, e / total, d / total, n / total, c / total);
  }
}
