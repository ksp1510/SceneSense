"use client";

import { useQuery } from "@tanstack/react-query";
import { getGuide, getRelated, getTopics, searchKnowledge } from "./api";
import { SEARCH_MAX, SEARCH_MIN } from "./schemas";

/** Guides are the same for everyone and change only with a deploy, so they are kept a while. */
const GUIDE_STALE_MS = 30 * 60 * 1000;

export const learnKeys = {
  all: ["learn"] as const,
  topics: ["learn", "topics"] as const,
  guide: (slug: string) => ["learn", "guide", slug] as const,
  search: (query: string) => ["learn", "search", query] as const,
  related: (sceneAnalysisId: string, intent: string) =>
    ["learn", "related", sceneAnalysisId, intent] as const,
};

export function useTopics() {
  return useQuery({ queryKey: learnKeys.topics, queryFn: getTopics, staleTime: GUIDE_STALE_MS });
}

export function useGuide(slug: string) {
  return useQuery({
    queryKey: learnKeys.guide(slug),
    queryFn: () => getGuide(slug),
    enabled: slug !== "",
    staleTime: GUIDE_STALE_MS,
  });
}

/** A search the API will accept; others don't run. */
export function isSearchable(query: string): boolean {
  const length = [...query.trim()].length;
  return length >= SEARCH_MIN && length <= SEARCH_MAX;
}

export function useKnowledgeSearch(query: string) {
  const trimmed = query.trim();
  return useQuery({
    queryKey: learnKeys.search(trimmed),
    queryFn: () => searchKnowledge(trimmed),
    enabled: isSearchable(trimmed),
    staleTime: GUIDE_STALE_MS,
  });
}

export function useRelatedReading(sceneAnalysisId: string, intent: string) {
  return useQuery({
    queryKey: learnKeys.related(sceneAnalysisId, intent),
    queryFn: () => getRelated(sceneAnalysisId, intent),
    staleTime: GUIDE_STALE_MS,
  });
}
