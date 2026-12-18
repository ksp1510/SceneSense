import type {
  Evidence,
  SensorFormat,
  SettingName,
  SettingStatus,
  StabilisationPresence,
} from "./schemas";

export const settingLabels: Record<SettingName, string> = {
  SHOOTING_MODE: "Shooting mode",
  APERTURE: "Aperture",
  SHUTTER_SPEED: "Shutter speed",
  ISO: "ISO",
  FOCUS_MODE: "Focus mode",
  FOCUS_AREA: "Focus area",
  METERING: "Metering",
  WHITE_BALANCE: "White balance",
  EXPOSURE_COMPENSATION: "Exposure compensation",
};

/** Shown only when a value isn't a plain fixed setting (ADR-0005). */
export const statusLabels: Record<SettingStatus, string | null> = {
  FIXED: null,
  RANGE: "Range",
  REQUIRES_METERING: "Needs your meter reading",
  UNSUPPORTED_BY_EQUIPMENT: "Not supported by your equipment",
};

export const evidenceLabels: Record<Evidence, string> = {
  SCENE_INFERENCE: "From the scene",
  EQUIPMENT_SPEC: "Manufacturer specification",
  USER_METER_READING: "Your meter reading",
  USER_INPUT: "Your equipment details",
  GENERIC_PROFILE: "Generic profile",
  UNVERIFIED_EQUIPMENT_SPEC: "Unverified specification",
};

export const sensorFormatLabels: Record<SensorFormat, string> = {
  MEDIUM_FORMAT: "Medium format",
  FULL_FRAME: "Full frame",
  APS_H: "APS-H (1.3×)",
  APS_C: "APS-C (1.5×)",
  APS_C_CANON: "APS-C, Canon (1.6×)",
  FOUR_THIRDS: "Micro Four Thirds (2×)",
  ONE_INCH: "1-inch (2.7×)",
};

export const stabilisationLabels: Record<StabilisationPresence, string> = {
  YES: "Yes",
  NO: "No",
  UNKNOWN: "Not sure",
};
