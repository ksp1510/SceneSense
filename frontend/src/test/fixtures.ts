import { HttpResponse } from "msw";
import type { SceneAnalysis } from "@/features/analysis/schemas";
import type { User } from "@/features/auth/types";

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
