package com.scenesense.photography.engine;

import com.scenesense.photography.exposure.ExposureMath;
import com.scenesense.photography.exposure.Stop;

/**
 * The exposure the user's own camera meters for the scene (ADR-0005, camera-meter loop), taken at 0
 * exposure compensation. Values are rounded to the nearest nominal third stop.
 */
public record MeterReading(Stop aperture, Stop shutter, Stop iso) {

  public MeterReading {
    if (aperture == null || shutter == null || iso == null) {
      throw new IllegalArgumentException("A meter reading needs aperture, shutter speed and ISO");
    }
  }

  public static MeterReading of(double fNumber, double shutterSeconds, double iso) {
    return new MeterReading(
        Stop.nearestAperture(fNumber), Stop.nearestShutter(shutterSeconds), Stop.nearestIso(iso));
  }

  /** EV₁₀₀ in thirds of a stop. */
  public int ev100Thirds() {
    return ExposureMath.ev100Thirds(aperture, shutter, iso);
  }
}
