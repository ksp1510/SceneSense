"use client";

import {
  useInfiniteQuery,
  useMutation,
  useQuery,
  useQueryClient,
  type QueryClient,
} from "@tanstack/react-query";
import type { SceneAnalysis } from "@/features/analysis/schemas";
import type { RecommendationInput } from "@/features/recommendations/api";
import {
  deleteAllHistory,
  deleteAnalysis,
  deleteSaved,
  deleteThumbnail,
  getAnalysis,
  getSaved,
  getThumbnail,
  listHistory,
  saveRecommendation,
  setFavourite,
  setFeedback,
  setNote,
} from "./api";
import type { FeedbackOutcome, HistoryPage, SavedRecommendation } from "./schemas";

/** Everything under "history" belongs to the signed-in user and is cleared on sign-out. */
export const historyKeys = {
  all: ["history"] as const,
  lists: ["history", "list"] as const,
  list: (favourites: boolean) => ["history", "list", { favourites }] as const,
  recent: ["history", "list", "recent"] as const,
  analysis: (id: string) => ["history", "analysis", id] as const,
  thumbnail: (id: string) => ["history", "thumbnail", id] as const,
  saved: (id: string) => ["history", "saved", id] as const,
};

export function useHistory(favourites: boolean) {
  return useInfiniteQuery({
    queryKey: historyKeys.list(favourites),
    queryFn: ({ pageParam }) => listHistory({ cursor: pageParam, favourites }),
    initialPageParam: undefined as string | undefined,
    getNextPageParam: (last) => last.nextCursor ?? undefined,
  });
}

/** The three latest analyses, for Home. */
export function useRecentHistory() {
  return useQuery({ queryKey: historyKeys.recent, queryFn: () => listHistory({ limit: 3 }) });
}

export function useAnalysis(id: string) {
  return useQuery({
    queryKey: historyKeys.analysis(id),
    queryFn: () => getAnalysis(id),
    enabled: id !== "",
  });
}

export function useSaved(id: string) {
  return useQuery({
    queryKey: historyKeys.saved(id),
    queryFn: () => getSaved(id),
    enabled: id !== "",
  });
}

/** An analysis's thumbnail as a Blob, cached; undefined when none was kept or while loading. */
export function useThumbnail(id: string, hasThumbnail: boolean): Blob | undefined {
  const query = useQuery({
    queryKey: historyKeys.thumbnail(id),
    queryFn: () => getThumbnail(id),
    enabled: hasThumbnail,
    staleTime: Infinity,
  });
  return hasThumbnail ? query.data : undefined;
}

/** After a change to one analysis: its detail and every list. */
function refreshAnalysis(client: QueryClient, analysisId: string) {
  void client.invalidateQueries({ queryKey: historyKeys.analysis(analysisId) });
  void client.invalidateQueries({ queryKey: historyKeys.lists });
}

/** Call after an analysis is created, so History and Home show it. */
export function useRefreshHistoryLists() {
  const client = useQueryClient();
  return () => void client.invalidateQueries({ queryKey: historyKeys.lists });
}

export function useSetNote(analysisId: string) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (note: string) => setNote(analysisId, note),
    retry: false,
    onSuccess: (analysis) => {
      client.setQueryData(historyKeys.analysis(analysisId), analysis);
      void client.invalidateQueries({ queryKey: historyKeys.lists });
    },
  });
}

export function useDeleteThumbnail(analysisId: string) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: () => deleteThumbnail(analysisId),
    retry: false,
    onSuccess: () => {
      // Mark it gone first, so nothing showing this analysis asks for the thumbnail again.
      client.setQueryData<SceneAnalysis>(historyKeys.analysis(analysisId), (old) =>
        old ? { ...old, hasThumbnail: false } : old,
      );
      client.removeQueries({ queryKey: historyKeys.thumbnail(analysisId) });
      refreshAnalysis(client, analysisId);
    },
  });
}

export function useDeleteAnalysis() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (analysisId: string) => deleteAnalysis(analysisId),
    retry: false,
    onSuccess: (_, analysisId) => {
      // Drop it from cached lists at once, so they don't ask for its thumbnail before refetching.
      client.setQueriesData<{ pages: HistoryPage[]; pageParams: unknown[] }>(
        { queryKey: historyKeys.lists, predicate: (q) => q.queryKey[2] !== "recent" },
        (old) =>
          old && {
            ...old,
            pages: old.pages.map((page) => ({
              ...page,
              items: page.items.filter((item) => item.id !== analysisId),
            })),
          },
      );
      client.setQueryData<HistoryPage>(
        historyKeys.recent,
        (old) => old && { ...old, items: old.items.filter((item) => item.id !== analysisId) },
      );
      client.removeQueries({ queryKey: historyKeys.analysis(analysisId) });
      client.removeQueries({ queryKey: historyKeys.thumbnail(analysisId) });
      void client.invalidateQueries({ queryKey: historyKeys.lists });
    },
  });
}

export function useDeleteAllHistory() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: deleteAllHistory,
    retry: false,
    onSuccess: () => {
      client.removeQueries({
        predicate: (q) => q.queryKey[0] === "history" && q.queryKey[1] !== "list",
      });
      void client.invalidateQueries({ queryKey: historyKeys.lists });
    },
  });
}

export function useSaveRecommendation() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (input: RecommendationInput) => saveRecommendation(input),
    retry: false,
    onSuccess: (saved) => {
      client.setQueryData(historyKeys.saved(saved.id), saved);
      refreshAnalysis(client, saved.sceneAnalysisId);
    },
  });
}

function useSavedMutation<V>(fn: (v: V) => Promise<SavedRecommendation>) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: fn,
    retry: false,
    onSuccess: (saved: SavedRecommendation) => {
      client.setQueryData(historyKeys.saved(saved.id), saved);
      refreshAnalysis(client, saved.sceneAnalysisId);
    },
  });
}

export function useSetFavourite(id: string) {
  return useSavedMutation((favourite: boolean) => setFavourite(id, favourite));
}

export function useSetFeedback(id: string) {
  return useSavedMutation((feedback: { outcomes: FeedbackOutcome[]; comment?: string }) =>
    setFeedback(id, feedback),
  );
}

export function useDeleteSaved() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: ({ id }: { id: string; analysisId: string }) => deleteSaved(id),
    retry: false,
    onSuccess: (_, { id, analysisId }) => {
      client.removeQueries({ queryKey: historyKeys.saved(id) });
      refreshAnalysis(client, analysisId);
    },
  });
}
