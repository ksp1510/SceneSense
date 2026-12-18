package com.scenesense.photography.equipment;

/** Where a profile's specifications come from. Shown with every value derived from them. */
public enum SpecSource {
  /** Verified against manufacturer documentation (Phase 4). */
  MANUFACTURER_VERIFIED,
  /**
   * From a catalogue entry drafted from manufacturer documentation but not yet checked by a person.
   * Offered only where unverified entries are switched on (development and previews, PHASE-4-PLAN
   * D4); never shown as a manufacturer specification.
   */
  MANUFACTURER_UNVERIFIED,
  /** Entered by the user. */
  USER_INPUT,
  /** A generic profile for a sensor format; values are typical, not specific to the user's gear. */
  GENERIC,
  /** Test and example data only. Never shown to users as real equipment. */
  MOCK
}
