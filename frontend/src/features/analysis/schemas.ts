import { z } from "zod";

/**
 * The scene-analysis API response (docs/API-SPECIFICATION.md#scene-analysis). `facts` mirrors
 * the backend's `scene-facts.v1` schema exactly; `schemas.test.ts` compares the enums with
 * backend/src/main/resources/ai/scene-facts.v1.schema.json so the two can't drift apart.
 *
 * These are scene facts only. Camera settings come from the recommendation engine (Phase 5).
 */

export const CONFIDENCE = ["LOW", "MEDIUM", "HIGH"] as const;
export const IMAGE_ISSUE = [
  "TOO_DARK",
  "TOO_BRIGHT",
  "MOTION_BLUR",
  "OUT_OF_FOCUS",
  "OBSTRUCTED",
  "NO_CLEAR_SCENE",
] as const;
export const SCENE_CATEGORY = [
  "LANDSCAPE",
  "CITYSCAPE",
  "ARCHITECTURE",
  "INTERIOR",
  "PORTRAIT",
  "GROUP",
  "STREET",
  "WILDLIFE",
  "PET",
  "SPORTS_ACTION",
  "EVENT_PERFORMANCE",
  "MACRO_CLOSE_UP",
  "FOOD",
  "STILL_LIFE",
  "NIGHT_SKY",
  "OTHER",
] as const;
export const ENVIRONMENT = ["INDOOR", "OUTDOOR", "UNCERTAIN"] as const;
export const SUBJECT_KIND = [
  "PERSON",
  "PEOPLE",
  "ANIMAL",
  "BIRD",
  "VEHICLE",
  "BUILDING",
  "LANDSCAPE_FEATURE",
  "PLANT",
  "FOOD",
  "OBJECT",
  "SKY",
  "NONE_CLEAR",
] as const;
export const DISTANCE = ["VERY_CLOSE", "CLOSE", "MEDIUM", "FAR", "VERY_FAR", "UNKNOWN"] as const;
export const LIGHT_SOURCE = [
  "DIRECT_SUN",
  "OVERCAST",
  "OPEN_SHADE",
  "GOLDEN_HOUR",
  "BLUE_HOUR",
  "NIGHT_ARTIFICIAL",
  "NIGHT_NATURAL",
  "INDOOR_ARTIFICIAL",
  "INDOOR_WINDOW",
  "MIXED",
  "UNKNOWN",
] as const;
export const LIGHT_QUALITY = ["HARD", "SOFT", "MIXED", "UNKNOWN"] as const;
export const LIGHT_DIRECTION = [
  "FRONT",
  "SIDE",
  "BACK",
  "TOP",
  "DIFFUSE",
  "MIXED",
  "UNKNOWN",
] as const;
export const APPARENT_BRIGHTNESS = [
  "VERY_DARK",
  "DARK",
  "MEDIUM",
  "BRIGHT",
  "VERY_BRIGHT",
] as const;
export const CONTRAST = ["LOW", "MEDIUM", "HIGH"] as const;
export const MOTION = [
  "STATIONARY",
  "SLOW",
  "MODERATE",
  "FAST",
  "UNPREDICTABLE",
  "UNKNOWN",
] as const;
export const CHALLENGE = [
  "HIGH_DYNAMIC_RANGE",
  "BACKLIGHT",
  "LOW_LIGHT",
  "MIXED_COLOUR_TEMPERATURE",
  "FAST_MOTION",
  "DISTANT_SUBJECT",
  "BUSY_BACKGROUND",
  "REFLECTIONS",
  "HAZE_OR_FOG",
  "WIND_MOVEMENT",
  "LOW_CONTRAST",
  "CAMERA_SHAKE_RISK",
] as const;

const text = z.string();

export const sceneFactsSchema = z.object({
  imageQuality: z.object({
    usable: z.boolean(),
    issues: z.array(z.enum(IMAGE_ISSUE)),
  }),
  sceneCategory: z.enum(SCENE_CATEGORY),
  sceneCategoryConfidence: z.enum(CONFIDENCE),
  environment: z.enum(ENVIRONMENT),
  primarySubject: z.object({
    description: text,
    kind: z.enum(SUBJECT_KIND),
    approximateDistance: z.enum(DISTANCE),
    confidence: z.enum(CONFIDENCE),
  }),
  secondarySubjects: z.array(text),
  lighting: z.object({
    source: z.enum(LIGHT_SOURCE),
    quality: z.enum(LIGHT_QUALITY),
    direction: z.enum(LIGHT_DIRECTION),
    apparentBrightness: z.enum(APPARENT_BRIGHTNESS),
    contrast: z.enum(CONTRAST),
    confidence: z.enum(CONFIDENCE),
  }),
  movement: z.object({
    primarySubject: z.enum(MOTION),
    description: text.nullable(),
    confidence: z.enum(CONFIDENCE),
  }),
  challenges: z.array(z.enum(CHALLENGE)),
  compositionSuggestions: z.array(text),
  observations: z.array(text),
  assumptions: z.array(text),
  uncertainties: z.array(text),
});

/** A saved recommendation as listed with its analysis (history, PHASE-7-PLAN §4). */
export const savedSummarySchema = z.object({
  id: z.string(),
  createdAt: z.string(),
  intent: z.string(),
  equipmentLabel: z.string(),
  engineVersion: z.string(),
  favourite: z.boolean(),
  hasFeedback: z.boolean(),
});

export const sceneAnalysisSchema = z.object({
  id: z.string(),
  createdAt: z.string(),
  schemaVersion: z.literal("scene-facts.v1"),
  facts: sceneFactsSchema,
  additionalContext: z.string().nullable(),
  image: z.object({ width: z.number().int(), height: z.number().int() }),
  // History (Phase 7). Defaulted so a response without them still parses.
  note: z.string().nullable().default(null),
  hasThumbnail: z.boolean().default(false),
  savedRecommendations: z.array(savedSummarySchema).default([]),
});

export type Confidence = (typeof CONFIDENCE)[number];
export type SceneFacts = z.infer<typeof sceneFactsSchema>;
export type SceneAnalysis = z.infer<typeof sceneAnalysisSchema>;
export type SavedSummary = z.infer<typeof savedSummarySchema>;

/** Same limit as the API (scenesense.analysis.max-context-length), counted in characters. */
export const MAX_CONTEXT_LENGTH = 500;

/** Characters as the server counts them (Unicode code points), not UTF-16 units. */
export function characterCount(value: string): number {
  return [...value].length;
}

export const analyzeFormSchema = z.object({
  /** Consent for this analysis only (PHASE-7-PLAN H4): never remembered, unticked each time. */
  keepThumbnail: z.boolean(),
  additionalContext: z
    .string()
    .refine((value) => characterCount(value.trim()) <= MAX_CONTEXT_LENGTH, {
      message: `Keep the description under ${MAX_CONTEXT_LENGTH} characters.`,
    }),
});

export type AnalyzeFormValues = z.infer<typeof analyzeFormSchema>;
