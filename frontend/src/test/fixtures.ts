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
  note: null,
  hasThumbnail: false,
  savedRecommendations: [],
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
      manufacturerTerm: null,
      status: "FIXED",
      evidence: ["SCENE_INFERENCE", "GENERIC_PROFILE"],
      value: "F8",
      display: "f/8",
      minimum: null,
      maximum: null,
      explanation: explanation("f/8 keeps the whole landscape sharp."),
      learnMore: [
        {
          guideSlug: "landscape",
          guideTitle: "Landscape photography",
          anchor: "aperture",
          heading: "A moderate aperture",
          status: "DRAFT",
        },
      ],
    },
    {
      setting: "SHUTTER_SPEED",
      manufacturerTerm: null,
      status: "REQUIRES_METERING",
      evidence: ["SCENE_INFERENCE", "GENERIC_PROFILE"],
      value: null,
      display: "Set by your camera's meter",
      minimum: null,
      maximum: null,
      explanation: explanation("The phone can't measure the light."),
      learnMore: [],
    },
    {
      setting: "ISO",
      manufacturerTerm: null,
      status: "RANGE",
      evidence: ["SCENE_INFERENCE", "GENERIC_PROFILE"],
      value: null,
      display: "ISO 200–800",
      minimum: "ISO 200",
      maximum: "ISO 800",
      explanation: explanation("Keep ISO low for clean detail."),
      learnMore: [],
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

// ---- Saved equipment and catalogue (Phase 4 step 3). Mock data for tests only. ----

const mockVerified = { status: "VERIFIED" as const, verifiedOn: "2026-12-19", retired: false };
const mockUnverified = { status: "UNVERIFIED" as const, verifiedOn: null, retired: false };

/** A kit as `GET /equipment` returns it: a catalogue body with a catalogue zoom and an own prime. */
export const testKit = {
  id: "kit-1",
  nickname: "Travel kit",
  isDefault: true,
  camera: {
    catalogueId: "mock-body",
    userEntered: null,
    name: "Mockmaker M1",
    source: "MANUFACTURER_VERIFIED",
    available: true,
  },
  lenses: [
    {
      index: 0,
      catalogueId: "mock-zoom",
      userEntered: null,
      name: "Mockmaker 24-105mm",
      source: "MANUFACTURER_UNVERIFIED",
      available: true,
      cropMode: false,
      focalLengthMinimumMm: 24,
      focalLengthMaximumMm: 105,
    },
    {
      index: 1,
      catalogueId: null,
      userEntered: {
        name: "Old 50",
        focalLengthMinimumMm: 50,
        focalLengthMaximumMm: 50,
        maximumApertureWide: 1.8,
        maximumApertureTele: 1.8,
        minimumAperture: 22,
        stabilisation: null,
      },
      name: "Old 50",
      source: "USER_INPUT",
      available: true,
      cropMode: false,
      focalLengthMinimumMm: 50,
      focalLengthMaximumMm: 50,
    },
  ],
  catalogueVersionAtSave: 1,
  createdAt: "2026-12-18T10:00:00Z",
  updatedAt: "2026-12-18T10:00:00Z",
};

export const testManufacturers = [
  { id: "CANON", name: "Canon" },
  { id: "SONY", name: "Sony" },
];

export const testCameras = [
  {
    id: "mock-body",
    manufacturer: "CANON",
    manufacturerName: "Mockmaker",
    model: "M1",
    type: "MIRRORLESS",
    sensorFormat: "FULL_FRAME",
    lensMount: "MOCK_MOUNT",
    builtInLensId: null,
    verification: mockVerified,
  },
  {
    id: "mock-compact",
    manufacturer: "CANON",
    manufacturerName: "Mockmaker",
    model: "C1",
    type: "COMPACT",
    sensorFormat: "APS_C",
    lensMount: null,
    builtInLensId: "mock-compact-lens",
    verification: mockUnverified,
  },
];

export const testLensesForBody = [
  {
    id: "mock-zoom",
    manufacturer: "CANON",
    manufacturerName: "Mockmaker",
    model: "24-105mm",
    lensMount: "MOCK_MOUNT",
    coverage: "FULL_FRAME",
    focalLengthMinimumMm: 24,
    focalLengthMaximumMm: 105,
    maximumApertureWide: 4,
    maximumApertureTele: 7.1,
    cropMode: false,
    verification: mockUnverified,
  },
  {
    id: "mock-crop-zoom",
    manufacturer: "CANON",
    manufacturerName: "Mockmaker",
    model: "18-45mm",
    lensMount: "MOCK_MOUNT",
    coverage: "APS_C",
    focalLengthMinimumMm: 18,
    focalLengthMaximumMm: 45,
    maximumApertureWide: 4.5,
    maximumApertureTele: 6.3,
    cropMode: true,
    verification: mockVerified,
  },
];

export const testCompactLens = [
  {
    id: "mock-compact-lens",
    manufacturer: "CANON",
    manufacturerName: "Mockmaker",
    model: "C1 built-in lens",
    lensMount: "FIXED",
    coverage: "APS_C",
    focalLengthMinimumMm: 18.3,
    focalLengthMaximumMm: 18.3,
    maximumApertureWide: 2.8,
    maximumApertureTele: 2.8,
    cropMode: false,
    verification: mockUnverified,
  },
];

export function testCatalogueDetail(id: string, title: string) {
  return {
    id,
    manufacturerName: "Mockmaker",
    model: id,
    sources: [
      {
        key: "spec",
        url: `https://example.com/${id}`,
        title,
        documentVersion: null,
        region: null,
        retrievedOn: "2026-12-18",
      },
    ],
    verification: mockUnverified,
  };
}

/** Mock history data (Phase 7), shaped as the API returns it. */
export function testHistoryItem(id: string, overrides: Record<string, unknown> = {}) {
  return {
    id,
    createdAt: "2026-12-17T12:00:00Z",
    sceneCategory: "LANDSCAPE",
    primarySubject: "Snow-capped mountain range",
    hasThumbnail: false,
    noteExcerpt: null,
    savedCount: 0,
    favouriteCount: 0,
    ...overrides,
  };
}

export const testSavedRecommendation = {
  id: "saved-1",
  sceneAnalysisId: "analysis-1",
  createdAt: "2026-12-17T12:05:00Z",
  updatedAt: "2026-12-17T12:05:00Z",
  favourite: false,
  intent: "BALANCED",
  equipmentLabel: "Generic APS-C body with Generic 18–55 mm f/3.5–5.6 kit zoom",
  engineVersion: "photography-engine.v1",
  currentEngineVersion: "photography-engine.v1",
  request: {
    sceneAnalysisId: "analysis-1",
    intent: "BALANCED",
    focalLengthMm: null,
    meterReading: null,
    equipment: { genericProfileId: "aps-c-kit-zoom" },
  },
  recommendation: testRecommendation,
  feedback: null as null | { outcomes: string[]; comment: string | null; updatedAt: string },
};

/** Knowledge API mock data (Phase 6). */
export const testTopics = [
  {
    id: "APERTURE",
    title: "Aperture",
    summary: "The lens opening.",
    guides: [
      { slug: "aperture", title: "Aperture", summary: "f-numbers.", status: "DRAFT", version: 1 },
    ],
  },
  { id: "MACRO", title: "Macro photography", summary: "Close-ups.", guides: [] },
];

export const testGuide = {
  slug: "aperture",
  title: "Aperture",
  topic: "APERTURE",
  summary: "What f-numbers mean.",
  status: "DRAFT",
  version: 2,
  sections: [
    {
      heading: "What the f-number means",
      anchor: "f-number",
      blocks: [
        { type: "PARAGRAPH", text: "A small number means a wide opening.", items: null },
        { type: "LIST", text: null, items: ["f/1.8 is wide.", "f/16 is narrow."] },
      ],
      tags: { settings: ["APERTURE"], intents: [], scenes: [], challenges: [] },
    },
  ],
  sources: [
    {
      id: "scenesense-guides",
      title: "SceneSense guides",
      publisher: "SceneSense",
      url: null,
      type: "SCENESENSE_GUIDE",
    },
    {
      id: "wp-f-number",
      title: "F-number",
      publisher: "Wikipedia",
      url: "https://en.wikipedia.org/wiki/F-number",
      type: "REFERENCE",
    },
  ],
};

export function testSearchHit(anchor: string, overrides: Record<string, unknown> = {}) {
  return {
    guideSlug: "aperture",
    guideTitle: "Aperture",
    heading: `Section ${anchor}`,
    anchor,
    excerpt: "To soften a background, open the aperture.",
    status: "DRAFT",
    source: {
      id: "scenesense-guides",
      title: "SceneSense guides",
      publisher: "SceneSense",
      url: null,
      type: "SCENESENSE_GUIDE",
    },
    matchedBy: ["KEYWORD"],
    ...overrides,
  };
}

/** Mock data: an Ask SceneSense answer as the API returns it (no real model answer captured). */
export const testAnswer = {
  question: "How do I blur the background?",
  status: "ANSWERED",
  mode: "SEMANTIC_AND_KEYWORD",
  paragraphs: [
    { text: "Open the aperture to a small f-number.", citations: [1] },
    { text: "Moving the subject away from the background helps too.", citations: [2, 1] },
  ],
  citations: [
    {
      number: 1,
      guideSlug: "aperture",
      guideTitle: "Aperture",
      heading: "Blurring the background",
      anchor: "background-blur",
      status: "DRAFT",
      source: {
        id: "scenesense-guides",
        title: "SceneSense guides",
        publisher: "SceneSense",
        url: null,
        type: "SCENESENSE_GUIDE",
      },
    },
    {
      number: 2,
      guideSlug: "portrait",
      guideTitle: "Portrait photography",
      heading: "Background and distance",
      anchor: "background",
      status: "DRAFT",
      source: {
        id: "scenesense-guides",
        title: "SceneSense guides",
        publisher: "SceneSense",
        url: null,
        type: "SCENESENSE_GUIDE",
      },
    },
  ],
  basedOnDrafts: true,
};
