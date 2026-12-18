import { apiRequest } from "@/lib/api/client";
import { sceneAnalysisSchema, type SceneAnalysis } from "@/features/analysis/schemas";
import type { RecommendationInput } from "@/features/recommendations/api";
import {
  historyPageSchema,
  savedRecommendationSchema,
  type FeedbackOutcome,
  type HistoryPage,
  type SavedRecommendation,
} from "./schemas";

export interface HistoryQuery {
  cursor?: string;
  limit?: number;
  favourites?: boolean;
}

export function listHistory(query: HistoryQuery = {}): Promise<HistoryPage> {
  const params = new URLSearchParams();
  if (query.cursor) params.set("cursor", query.cursor);
  if (query.limit) params.set("limit", String(query.limit));
  if (query.favourites) params.set("favourites", "true");
  const search = params.toString();
  return apiRequest(`/scene-analyses${search ? `?${search}` : ""}`, { schema: historyPageSchema });
}

const path = (id: string) => `/scene-analyses/${encodeURIComponent(id)}`;
const savedPath = (id: string) => `/saved-recommendations/${encodeURIComponent(id)}`;

export function getAnalysis(id: string): Promise<SceneAnalysis> {
  return apiRequest(path(id), { schema: sceneAnalysisSchema });
}

export function setNote(id: string, note: string): Promise<SceneAnalysis> {
  return apiRequest(`${path(id)}/note`, {
    method: "PUT",
    body: { note },
    schema: sceneAnalysisSchema,
  });
}

/** The thumbnail kept with consent. It needs the bearer token, so it's fetched as a Blob. */
export function getThumbnail(id: string): Promise<Blob> {
  return apiRequest<Blob>(`${path(id)}/thumbnail`, { blob: true });
}

export function deleteThumbnail(id: string): Promise<void> {
  return apiRequest(`${path(id)}/thumbnail`, { method: "DELETE" });
}

export function deleteAnalysis(id: string): Promise<void> {
  return apiRequest(path(id), { method: "DELETE" });
}

export function deleteAllHistory(): Promise<void> {
  return apiRequest("/scene-analyses?confirm=all", { method: "DELETE" });
}

/** Saves a recommendation: the server runs the engine for the same request and keeps the result. */
export function saveRecommendation(input: RecommendationInput): Promise<SavedRecommendation> {
  return apiRequest("/saved-recommendations", {
    method: "POST",
    body: input,
    schema: savedRecommendationSchema,
  });
}

export function getSaved(id: string): Promise<SavedRecommendation> {
  return apiRequest(savedPath(id), { schema: savedRecommendationSchema });
}

export function setFavourite(id: string, favourite: boolean): Promise<SavedRecommendation> {
  return apiRequest(`${savedPath(id)}/favourite`, {
    method: "PUT",
    body: { favourite },
    schema: savedRecommendationSchema,
  });
}

export function setFeedback(
  id: string,
  feedback: { outcomes: FeedbackOutcome[]; comment?: string },
): Promise<SavedRecommendation> {
  return apiRequest(`${savedPath(id)}/feedback`, {
    method: "PUT",
    body: feedback,
    schema: savedRecommendationSchema,
  });
}

export function deleteSaved(id: string): Promise<void> {
  return apiRequest(savedPath(id), { method: "DELETE" });
}
