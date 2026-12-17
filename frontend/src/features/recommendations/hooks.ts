"use client";

import { useMutation, useQuery } from "@tanstack/react-query";
import { useMemo, useSyncExternalStore } from "react";
import { createRecommendation, getGenericProfiles, getIntents } from "./api";
import {
  parseEquipmentChoice,
  readStoredEquipment,
  saveEquipmentChoice,
  subscribeToEquipmentChoice,
  type EquipmentChoice,
} from "./equipment";

/** Catalogue data changes only with a backend release. */
const CATALOGUE = { staleTime: Infinity, gcTime: Infinity } as const;

export function useIntents() {
  return useQuery({ queryKey: ["intents"], queryFn: getIntents, ...CATALOGUE });
}

export function useGenericProfiles() {
  return useQuery({
    queryKey: ["equipment", "generic-profiles"],
    queryFn: getGenericProfiles,
    ...CATALOGUE,
  });
}

/** Deterministic and free, but still never retried: a failed request shows its error. */
export function useRecommendation() {
  return useMutation({ mutationFn: createRecommendation, retry: false });
}

/** The equipment saved in this browser, kept in step across tabs. Null until one is chosen. */
export function useEquipmentChoice(): {
  choice: EquipmentChoice | null;
  save: (choice: EquipmentChoice) => void;
} {
  const raw = useSyncExternalStore(subscribeToEquipmentChoice, readStoredEquipment, () => null);
  const choice = useMemo(() => parseEquipmentChoice(raw), [raw]);
  return { choice, save: saveEquipmentChoice };
}
