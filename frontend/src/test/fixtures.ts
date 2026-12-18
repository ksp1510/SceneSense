import { HttpResponse } from "msw";
import type { SceneAnalysis } from "@/features/analysis/schemas";
import type { User } from "@/features/auth/types";
import type { GenericProfile, Intent, Recommendation } from "@/features/recommendations/schemas";

/** Mock data for tests only. */
export const testUser: User = {
  id: "u-1",
  email: "ada@example.com",
  displayName: "Ada",
  roles: ["USER"],
  preferences: { experienceLevel: "BEGINNER", preferredUnits: "METRIC" },
  createdAt: "2026-12-01T10:00:00Z",
};

export function authResponse(token = "access-1", user: User = testUser) {
  return { accessToken: token, tokenType: "Bearer", expiresIn: 900, user };
}

export function problem(
  status: number,
  code: string,
  detail: string,
  details: { field: string; message: string }[] = [],
) {
  return HttpResponse.json(
    {
      type: `https://scenesense.app/problems/${code.toLowerCase()}`,
      title: code,
      status,
      detail,
      code,
      timestamp: "2026-12-10T10:00:00Z",
      details,
      traceId: "trace-1",
    },
    { status, headers: { "Content-Type": "application/problem+json" } },
  );
}

/** A scene analysis as the API returns it. Mock data for tests only. */
export const testSceneAnalysis: SceneAnalysis = {
  id: "analysis-1",
  createdAt: "2026-12-17T12:00:00Z",
  schemaVersion: "scene-facts.v1",
  additionalContext: null,
  image: { width: 1536, height: 864 },
  facts: {
    imageQuality: { usable: true, issues: [] },
    sceneCategory: "LANDSCAPE",
    sceneCategoryConfidence: "HIGH",
    environment: "OUTDOOR",
    primarySubject: {
      description: "Snow-capped mountain range",
      kind: "LANDSCAPE_FEATURE",
      approximateDistance: "VERY_FAR",
      confidence: "HIGH",
    },
    secondarySubjects: ["Lake", "Pine trees"],
    lighting: {
      source: "GOLDEN_HOUR",
      quality: "SOFT",
      direction: "BACK",
      apparentBrightness: "MEDIUM",
      contrast: "HIGH",
      confidence: "MEDIUM",
    },
    movement: { primarySubject: "STATIONARY", description: null, confidence: "LOW" },
    challenges: ["HIGH_DYNAMIC_RANGE", "BACKLIGHT"],
    compositionSuggestions: ["Place the horizon on the lower third to give the peaks room"],
    observations: ["Bright sky above shaded foreground trees"],
    assumptions: ["The sun is setting rather than rising"],
    uncertainties: ["Actual scene brightness can't be measured from a phone frame"],
  },
};

// ---- Recommendations (mock data for tests only) ----

export const testIntents: Intent[] = [
  {
    id: "BALANCED",
    name: "Balanced",
    description: "A well-rounded photograph.",
    isDefault: true,
  },
  {
    id: "MAXIMUM_SHARPNESS",
    name: "Maximum sharpness",
    description: "As much detail as the lens can give.",
    isDefault: false,
  },
];

const unknownStabilisation = { presence: "UNKNOWN", ratedStops: null } as const;

export const testGenericProfiles: GenericProfile[] = [
  {
    id: "aps-c-kit-zoom",
    name: "APS-C camera, kit zoom",
    description: "An APS-C body with an 18–55 mm f/3.5–5.6 class kit zoom.",
    camera: {
      name: "Generic APS-C body",
      sensorFormat: "APS_C",
      cropFactor: 1.5,
      isoMinimum: 200,
      isoMaximum: 6400,
      slowestShutterSeconds: 30,
      fastestShutterSeconds: 0.00025,
      stabilisation: unknownStabilisation,
      focusAreas: ["SINGLE_POINT", "WIDE"],
      meteringModes: ["EVALUATIVE", "CENTRE_WEIGHTED"],
      supportsBracketing: false,
    },
    lens: {
      name: "Generic 18–55 mm f/3.5–5.6 kit zoom",
      focalLengthMinimumMm: 18,
      focalLengthMaximumMm: 55,
      maximumApertureWide: 3.5,
      maximumApertureTele: 5.6,
      minimumAperture: 22,
      stabilisation: unknownStabilisation,
    },
  },
  {
    id: "full-frame-50mm-prime",
    name: "Full-frame camera, 50 mm prime",
    description: "A full-frame body with a 50 mm f/1.8 class prime.",
    camera: {
      name: "Generic full-frame body",
      sensorFormat: "FULL_FRAME",
      cropFactor: 1,
      isoMinimum: 200,
      isoMaximum: 6400,
      slowestShutterSeconds: 30,
      fastestShutterSeconds: 0.00025,
      stabilisation: unknownStabilisation,
      focusAreas: ["SINGLE_POINT", "WIDE"],
      meteringModes: ["EVALUATIVE", "CENTRE_WEIGHTED"],
      supportsBracketing: false,
    },
    lens: {
      name: "Generic 50 mm f/1.8 prime",
      focalLengthMinimumMm: 50,
      focalLengthMaximumMm: 50,
      maximumApertureWide: 1.8,
      maximumApertureTele: 1.8,
      minimumAperture: 16,
      stabilisation: unknownStabilisation,
    },
  },
];

const explanation = (reason: string) => ({
  reason,
  expectedResult: "A sharp landscape.",
  tradeOffs: "None worth noting.",
  adjustment: "Narrow the aperture for more depth.",
});

export const testRecommendation: Recommendation = {
  sceneAnalysisId: "analysis-1",
  engineVersion: "photography-engine.v1",
  intent: "BALANCED",
  intentVersion: 1,
  heuristicsVersion: 1,
  equipment: {
    genericProfileId: "aps-c-kit-zoom",
    cameraName: "Generic APS-C body",
    cameraSource: "GENERIC",
    lensName: "Generic 18–55 mm f/3.5–5.6 kit zoom",
    lensSource: "GENERIC",
    focalLengthMm: null,
  },
  settings: [
    {
      setting: "APERTURE",
      status: "FIXED",
      evidence: ["SCENE_INFERENCE", "GENERIC_PROFILE"],
      value: "F8",
      display: "f/8",
      minimum: null,
      maximum: null,
      explanation: explanation("f/8 keeps the whole landscape sharp."),
    },
    {
      setting: "SHUTTER_SPEED",
      status: "REQUIRES_METERING",
      evidence: ["SCENE_INFERENCE", "GENERIC_PROFILE"],
      value: null,
      display: "Set by your camera's meter",
      minimum: null,
      maximum: null,
      explanation: explanation("The phone can't measure the light."),
    },
    {
      setting: "ISO",
      status: "RANGE",
      evidence: ["SCENE_INFERENCE", "GENERIC_PROFILE"],
      value: null,
      display: "ISO 200–800",
      minimum: "ISO 200",
      maximum: "ISO 800",
      explanation: explanation("Keep ISO low for clean detail."),
    },
  ],
  shutterFloor: {
    value: "1/80",
    display: "1/80 s",
    cause: "CAMERA_SHAKE",
    handheldOnly: true,
    tripodLimit: null,
    explanation: "Slower than this, hand-held shots may blur.",
  },
  shutterTarget: null,
  meteredExposure: null,
  warnings: [],
  assumptions: [
    {
      code: "GENERIC_EQUIPMENT",
      message: "These settings use a generic equipment profile.",
    },
  ],
  equipmentAdvice: [],
  alternatives: [],
};
