package com.scenesense.photography.equipment;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * What a catalogue entry adds to a camera-and-lens profile (PHASE-4-PLAN D6, D8, §4.2).
 *
 * @param filledFromGeneric camera values the manufacturer doesn't state, taken from the generic
 *     floor instead; a filled ISO or shutter limit adds {@code GENERIC_PROFILE} evidence
 * @param cropMode the camera crops the frame because the lens covers a smaller format
 * @param electronicFastestShutterSeconds the electronic shutter's fastest speed when it is faster
 *     than the mechanical one the engine plans with; null otherwise
 * @param electronicShutterOnly the camera has no mechanical shutter, so every shot uses the
 *     electronic one (D8)
 */
public record EquipmentDetails(
    Set<CameraField> filledFromGeneric,
    boolean cropMode,
    Double electronicFastestShutterSeconds,
    boolean electronicShutterOnly) {

  public static final EquipmentDetails NONE = new EquipmentDetails(Set.of(), false, null, false);

  /** A camera value that can be filled from the generic floor when the manufacturer omits it. */
  public enum CameraField {
    ISO_MINIMUM("lowest native ISO", true),
    ISO_MAXIMUM("highest native ISO", true),
    SLOWEST_SHUTTER("slowest shutter speed", true),
    FASTEST_SHUTTER("fastest shutter speed", true),
    EXPOSURE_MODES("exposure modes", false),
    FOCUS_MODES("focus modes", false),
    FOCUS_AREAS("focus areas", false),
    METERING_MODES("metering modes", false),
    RAW("RAW recording", false),
    BRACKETING("exposure bracketing", false);

    private final String label;
    private final boolean exposureLimit;

    CameraField(String label, boolean exposureLimit) {
      this.label = label;
      this.exposureLimit = exposureLimit;
    }

    public String label() {
      return label;
    }

    /** An ISO or shutter limit: filling it affects the exposure values the engine can choose. */
    public boolean exposureLimit() {
      return exposureLimit;
    }
  }

  /** True when an ISO or shutter limit came from the generic floor. */
  public boolean exposureLimitFilled() {
    return filledFromGeneric.stream().anyMatch(CameraField::exposureLimit);
  }

  public EquipmentDetails {
    filledFromGeneric =
        filledFromGeneric == null || filledFromGeneric.isEmpty()
            ? Set.of()
            : Collections.unmodifiableSet(EnumSet.copyOf(filledFromGeneric));
    CameraSpec.require(
        electronicFastestShutterSeconds == null || electronicFastestShutterSeconds > 0,
        "electronicFastestShutterSeconds must be positive");
  }
}
