package com.scenesense.photography.equipment;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * What the engine needs to know about a camera body (PROJECT-INSTRUCTIONS §5). Limits are nominal
 * values as the manufacturer states them; native ISO only, not extended.
 *
 * @param cropFactor overrides the format's nominal crop factor when the manufacturer states one
 */
public record CameraSpec(
    String name,
    SpecSource source,
    SensorFormat sensorFormat,
    Double cropFactor,
    String lensMount,
    double isoMinimum,
    double isoMaximum,
    double slowestShutterSeconds,
    double fastestShutterSeconds,
    Set<ExposureMode> exposureModes,
    Set<FocusMode> focusModes,
    Set<FocusArea> focusAreas,
    Set<MeteringMode> meteringModes,
    Stabilisation bodyStabilisation,
    boolean supportsRaw,
    boolean supportsBracketing) {

  public CameraSpec {
    require(name != null && !name.isBlank(), "name is required");
    require(source != null && sensorFormat != null, "source and sensorFormat are required");
    require(cropFactor == null || (cropFactor > 0.5 && cropFactor < 10), "cropFactor out of range");
    require(isoMinimum > 0 && isoMaximum >= isoMinimum, "ISO range is invalid");
    require(
        fastestShutterSeconds > 0 && slowestShutterSeconds >= fastestShutterSeconds,
        "shutter range is invalid");
    require(exposureModes != null && !exposureModes.isEmpty(), "exposureModes is required");
    require(focusModes != null && !focusModes.isEmpty(), "focusModes is required");
    require(focusAreas != null && !focusAreas.isEmpty(), "focusAreas is required");
    require(meteringModes != null && !meteringModes.isEmpty(), "meteringModes is required");
    // EnumSet: a fixed iteration order keeps fallbacks deterministic.
    exposureModes = enumSet(exposureModes);
    focusModes = enumSet(focusModes);
    focusAreas = enumSet(focusAreas);
    meteringModes = enumSet(meteringModes);
    bodyStabilisation = bodyStabilisation == null ? Stabilisation.UNKNOWN : bodyStabilisation;
  }

  public double effectiveCropFactor() {
    return cropFactor != null ? cropFactor : sensorFormat.cropFactor();
  }

  static <E extends Enum<E>> Set<E> enumSet(Set<E> values) {
    return Collections.unmodifiableSet(EnumSet.copyOf(values));
  }

  static void require(boolean condition, String message) {
    if (!condition) {
      throw new IllegalArgumentException(message);
    }
  }
}
