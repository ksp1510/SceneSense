"use client";

import { useIntents } from "@/features/recommendations/hooks";

/** The intent's display name from the intent catalogue, or its id while that loads. */
export function useIntentName(): (id: string) => string {
  const intents = useIntents();
  return (id) => intents.data?.find((i) => i.id === id)?.name ?? id;
}
