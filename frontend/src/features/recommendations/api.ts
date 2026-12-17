import { z } from "zod";
import { apiRequest } from "@/lib/api/client";
import type { EquipmentRequest } from "./equipment";
import {
  genericProfileSchema,
  intentSchema,
  recommendationSchema,
  type GenericProfile,
  type Intent,
  type Recommendation,
} from "./schemas";

export interface MeterReadingInput {
  aperture: number;
  shutterSeconds: number;
  iso: number;
}

export interface RecommendationInput {
  sceneAnalysisId: string;
  equipment: EquipmentRequest;
  intent?: string;
  focalLengthMm?: number;
  meterReading?: MeterReadingInput;
}

/** Runs the photography engine for one of the user's scene analyses. No AI call; nothing stored. */
export function createRecommendation(input: RecommendationInput): Promise<Recommendation> {
  return apiRequest("/recommendations", {
    method: "POST",
    body: input,
    schema: recommendationSchema,
  });
}

export function getIntents(): Promise<Intent[]> {
  return apiRequest("/intents", { schema: z.array(intentSchema) });
}

export function getGenericProfiles(): Promise<GenericProfile[]> {
  return apiRequest("/equipment/generic-profiles", { schema: z.array(genericProfileSchema) });
}
