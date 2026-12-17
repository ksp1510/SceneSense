package com.scenesense.photography.model;

/** ADR-0005. A REQUIRES_METERING value is never shown as a number. */
public enum SettingStatus {
  FIXED,
  RANGE,
  REQUIRES_METERING,
  UNSUPPORTED_BY_EQUIPMENT
}
