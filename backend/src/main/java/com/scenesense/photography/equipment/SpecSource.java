package com.scenesense.photography.equipment;

/** Where a profile's specifications come from. Shown with every value derived from them. */
public enum SpecSource {
  /** Verified against manufacturer documentation (Phase 4). */
  MANUFACTURER_VERIFIED,
  /** Entered by the user. */
  USER_INPUT,
  /** A generic profile for a sensor format; values are typical, not specific to the user's gear. */
  GENERIC,
  /** Test and example data only. Never shown to users as real equipment. */
  MOCK
}
