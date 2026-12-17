package com.scenesense.photography.exposure;

/**
 * Exposure relationships (TDD §6.2). EV₁₀₀ = log₂(N²/t) − log₂(ISO/100). These relate settings to
 * each other; none of them measures a scene. A scene's brightness comes only from the user's camera
 * meter (ADR-0005).
 */
public final class ExposureMath {

  private ExposureMath() {}

  /** Exposure value at ISO 100 for exact settings. */
  public static double ev100(double fNumber, double shutterSeconds, double iso) {
    requirePositive(fNumber, "fNumber");
    requirePositive(shutterSeconds, "shutterSeconds");
    requirePositive(iso, "iso");
    return log2(fNumber * fNumber / shutterSeconds) - log2(iso / 100.0);
  }

  /** Exposure value at ISO 100 for nominal third-stop settings, in thirds of a stop. Exact. */
  public static int ev100Thirds(Stop aperture, Stop shutter, Stop iso) {
    requireKind(aperture, Stop.Kind.APERTURE);
    requireKind(shutter, Stop.Kind.SHUTTER);
    requireKind(iso, Stop.Kind.ISO);
    return aperture.index() + shutter.index() - iso.index();
  }

  static double log2(double value) {
    return Math.log(value) / Math.log(2);
  }

  private static void requirePositive(double value, String name) {
    if (!(value > 0) || Double.isInfinite(value)) {
      throw new IllegalArgumentException(name + " must be a positive number");
    }
  }

  private static void requireKind(Stop stop, Stop.Kind kind) {
    if (stop.kind() != kind) {
      throw new IllegalArgumentException("Expected a " + kind + " stop, got " + stop);
    }
  }
}
