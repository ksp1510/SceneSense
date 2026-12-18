package com.scenesense.photography.model;

/** ADR-0005: what a recommended value is based on. */
public enum EvidenceSource {
  SCENE_INFERENCE,
  EQUIPMENT_SPEC,
  USER_METER_READING,
  USER_INPUT,
  /**
   * Limited by a generic equipment profile (or test data): conservative values for a class of
   * equipment, not the specification of the user's own camera or lens.
   */
  GENERIC_PROFILE,
  /**
   * Limited by a catalogue entry taken from manufacturer documentation that nobody has checked yet
   * (PHASE-4-PLAN D4). Never counts as {@link #EQUIPMENT_SPEC}.
   */
  UNVERIFIED_EQUIPMENT_SPEC
}
