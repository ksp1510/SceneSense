import { apiRequest } from "@/lib/api/client";
import {
  answerResultSchema,
  guideSchema,
  relatedResultSchema,
  searchResultSchema,
  topicsSchema,
  type AnswerResult,
  type Guide,
  type RelatedResult,
  type SearchResult,
  type Topic,
} from "./schemas";

export function getTopics(): Promise<Topic[]> {
  return apiRequest("/knowledge/topics", { schema: topicsSchema });
}

export function getGuide(slug: string): Promise<Guide> {
  return apiRequest(`/knowledge/guides/${encodeURIComponent(slug)}`, { schema: guideSchema });
}

/** Leaves `topic` out when not filtering: an empty value is refused. */
export function searchKnowledge(query: string, topic?: string): Promise<SearchResult> {
  const params = new URLSearchParams({ q: query });
  if (topic) params.set("topic", topic);
  return apiRequest(`/knowledge/search?${params.toString()}`, { schema: searchResultSchema });
}

/** A POST, so the question stays out of the address and server logs. */
export function askQuestion(question: string): Promise<AnswerResult> {
  return apiRequest("/knowledge/ask", {
    method: "POST",
    body: { question },
    schema: answerResultSchema,
  });
}

export function getRelated(sceneAnalysisId: string, intent: string): Promise<RelatedResult> {
  const params = new URLSearchParams({ sceneAnalysisId, intent });
  return apiRequest(`/knowledge/related?${params.toString()}`, { schema: relatedResultSchema });
}
