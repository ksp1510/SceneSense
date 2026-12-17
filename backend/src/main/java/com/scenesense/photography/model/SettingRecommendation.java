package com.scenesense.photography.model;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * One recommended setting.
 *
 * @param code machine value: an enum name ("APERTURE_PRIORITY") or a nominal stop label ("5.6");
 *     null when the status is REQUIRES_METERING
 * @param display the value as the user reads it ("f/5.6", "ISO 100–400"); for REQUIRES_METERING a
 *     sentence such as "Meter on your camera", never a number
 * @param minimum for RANGE, the lower end as a nominal label
 * @param maximum for RANGE, the upper end as a nominal label
 */
public record SettingRecommendation(
    Setting setting,
    SettingStatus status,
    Set<EvidenceSource> evidence,
    String code,
    String display,
    String minimum,
    String maximum,
    Explanation explanation) {

  public SettingRecommendation {
    if (setting == null || status == null || evidence == null || evidence.isEmpty()) {
      throw new IllegalArgumentException("setting, status and evidence are required");
    }
    if (display == null || display.isBlank() || explanation == null) {
      throw new IllegalArgumentException(setting + ": display and explanation are required");
    }
    if (status == SettingStatus.REQUIRES_METERING && (code != null || display.matches(".*\\d.*"))) {
      throw new IllegalArgumentException(
          setting + ": a value that requires metering has no number");
    }
    if (status == SettingStatus.RANGE && (minimum == null || maximum == null)) {
      throw new IllegalArgumentException(setting + ": a range needs both ends");
    }
    evidence = Collections.unmodifiableSet(EnumSet.copyOf(evidence));
  }
}
