import { z } from "zod";

/**
 * The recommendation API (docs/API-SPECIFICATION.md#recommendations). Values are calculated by
 * the backend's photography engine; the web app only displays them.
 */

export const SETTING = [
  "SHOOTING_MODE",
  "APERTURE",
  "SHUTTER_SPEED",
  "ISO",
  "FOCUS_MODE",
  "FOCUS_AREA",
  "METERING",
  "WHITE_BALANCE",
  "EXPOSURE_COMPENSATION",
] as const;
export const SETTING_STATUS = [
  "FIXED",
  "RANGE",
  "REQUIRES_METERING",
  "UNSUPPORTED_BY_EQUIPMENT",
] as const;
export const EVIDENCE = [
  "SCENE_INFERENCE",
  "EQUIPMENT_SPEC",
  "USER_METER_READING",
  "USER_INPUT",
  "GENERIC_PROFILE",
  // From a catalogue entry nobody has checked yet: local review only (PHASE-4-PLAN D4).
  "UNVERIFIED_EQUIPMENT_SPEC",
] as const;
export const SPEC_SOURCE = [
  "MANUFACTURER_VERIFIED",
  "MANUFACTURER_UNVERIFIED",
  "USER_INPUT",
  "GENERIC",
  "MOCK",
] as const;
export const SENSOR_FORMAT = [
  "MEDIUM_FORMAT",
  "FULL_FRAME",
  "APS_H",
  "APS_C",
  "APS_C_CANON",
  "FOUR_THIRDS",
  "ONE_INCH",
] as const;
export const STABILISATION_PRESENCE = ["YES", "NO", "UNKNOWN"] as const;

export type SettingName = (typeof SETTING)[number];
export type SettingStatus = (typeof SETTING_STATUS)[number];
export type Evidence = (typeof EVIDENCE)[number];
export type SensorFormat = (typeof SENSOR_FORMAT)[number];
export type StabilisationPresence = (typeof STABILISATION_PRESENCE)[number];

const notice = z.object({ code: z.string(), message: z.string() });

/**
 * Saved recommendations (Phase 7) keep the response exactly as it was, and are parsed with this
 * schema years later. A field added here must be optional or defaulted, never required, or older
 * saves stop opening.
 */
export const recommendationSchema = z.object({
  sceneAnalysisId: z.string(),
  engineVersion: z.string(),
  intent: z.string(),
  intentVersion: z.number(),
  heuristicsVersion: z.number(),
  equipment: z.object({
    genericProfileId: z.string().nullable(),
    cameraName: z.string(),
    cameraSource: z.enum(SPEC_SOURCE),
    lensName: z.string(),
    lensSource: z.enum(SPEC_SOURCE),
    focalLengthMm: z.number().nullable(),
  }),
  settings: z.array(
    z.object({
      setting: z.enum(SETTING),
      status: z.enum(SETTING_STATUS),
      evidence: z.array(z.enum(EVIDENCE)),
      value: z.string().nullable(),
      display: z.string(),
      minimum: z.string().nullable(),
      maximum: z.string().nullable(),
      explanation: z.object({
        reason: z.string(),
        expectedResult: z.string().nullable(),
        tradeOffs: z.string().nullable(),
        adjustment: z.string().nullable(),
      }),
      /** The camera maker's own name for the value (Phase 4 step 4); catalogue cameras only. */
      manufacturerTerm: z
        .object({
          name: z.string(),
          sourceUrl: z.string(),
          sourceTitle: z.string(),
          verification: z.enum(["VERIFIED", "UNVERIFIED"]),
        })
        .nullable()
        .default(null),
      /** Guide sections about this setting (Phase 6); absent from older saves and APIs. */
      learnMore: z
        .array(
          z.object({
            guideSlug: z.string(),
            guideTitle: z.string(),
            anchor: z.string(),
            heading: z.string(),
            status: z.string(),
          }),
        )
        .default([]),
    }),
  ),
  shutterFloor: z
    .object({
      value: z.string(),
      display: z.string(),
      cause: z.enum(["SUBJECT_MOTION", "CAMERA_SHAKE"]),
      handheldOnly: z.boolean(),
      tripodLimit: z.string().nullable(),
      explanation: z.string(),
    })
    .nullable(),
  /** A blur intent's target: a guideline, never the shutter speed itself (ADR-0005). */
  shutterTarget: z
    .object({
      value: z.string(),
      display: z.string(),
      kind: z.enum(["PANNING", "FLOWING", "NIGHT_LIGHTS"]),
      explanation: z.string(),
    })
    .nullable()
    // Absent from responses of an API older than this field (the deploy order isn't guaranteed).
    .default(null),
  meteredExposure: z
    .object({ aperture: z.string(), shutter: z.string(), iso: z.string(), ev100: z.number() })
    .nullable(),
  warnings: z.array(notice),
  assumptions: z.array(notice),
  equipmentAdvice: z.array(notice),
  alternatives: z.array(
    z.object({
      code: z.string(),
      title: z.string(),
      settings: z.string(),
      tradeOff: z.string(),
      score: z.number().nullable(),
    }),
  ),
});

export type Recommendation = z.infer<typeof recommendationSchema>;
export type SettingRecommendation = Recommendation["settings"][number];

export const intentSchema = z.object({
  id: z.string(),
  name: z.string(),
  description: z.string(),
  isDefault: z.boolean(),
});
export type Intent = z.infer<typeof intentSchema>;

const stabilisation = z.object({
  presence: z.enum(STABILISATION_PRESENCE),
  ratedStops: z.number().nullable(),
});

export const genericProfileSchema = z.object({
  id: z.string(),
  name: z.string(),
  description: z.string(),
  camera: z.object({
    name: z.string(),
    sensorFormat: z.enum(SENSOR_FORMAT),
    cropFactor: z.number(),
    isoMinimum: z.number(),
    isoMaximum: z.number(),
    slowestShutterSeconds: z.number(),
    fastestShutterSeconds: z.number(),
    stabilisation,
    focusAreas: z.array(z.string()),
    meteringModes: z.array(z.string()),
    supportsBracketing: z.boolean(),
  }),
  lens: z.object({
    name: z.string(),
    focalLengthMinimumMm: z.number(),
    focalLengthMaximumMm: z.number(),
    maximumApertureWide: z.number(),
    maximumApertureTele: z.number(),
    minimumAperture: z.number(),
    stabilisation,
  }),
});
export type GenericProfile = z.infer<typeof genericProfileSchema>;
