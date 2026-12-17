package com.scenesense.photography.equipment;

/**
 * Sensor formats with their nominal crop factors (diagonal relative to 36 × 24 mm). A profile may
 * state its own crop factor; this is the default for the format.
 */
public enum SensorFormat {
  MEDIUM_FORMAT(0.79),
  FULL_FRAME(1.0),
  APS_H(1.3),
  APS_C(1.5),
  APS_C_CANON(1.6),
  FOUR_THIRDS(2.0),
  ONE_INCH(2.7);

  private final double cropFactor;

  SensorFormat(double cropFactor) {
    this.cropFactor = cropFactor;
  }

  public double cropFactor() {
    return cropFactor;
  }
}
