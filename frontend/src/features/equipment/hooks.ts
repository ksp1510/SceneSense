"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import {
  createKit,
  deleteKit,
  getCamera,
  getCameras,
  getLens,
  getLensesFor,
  getManufacturers,
  listKits,
  makeDefaultKit,
  replaceKit,
  type CameraQuery,
} from "./api";
import type { KitRequest } from "./kit";

/** Catalogue data changes only with a backend release. */
const CATALOGUE = { staleTime: Infinity, gcTime: Infinity } as const;

export const kitsQueryKey = ["equipment", "kits"] as const;

export function useManufacturers() {
  return useQuery({
    queryKey: ["catalogue", "manufacturers"],
    queryFn: getManufacturers,
    ...CATALOGUE,
  });
}

export function useCameras(query: CameraQuery, enabled = true) {
  return useQuery({
    queryKey: ["catalogue", "cameras", query],
    queryFn: () => getCameras(query),
    enabled,
    ...CATALOGUE,
  });
}

export function useLensesFor(cameraId: string | null) {
  return useQuery({
    queryKey: ["catalogue", "lenses", cameraId],
    queryFn: () => getLensesFor(cameraId as string),
    enabled: cameraId !== null,
    ...CATALOGUE,
  });
}

export function useCameraDetail(id: string | null) {
  return useQuery({
    queryKey: ["catalogue", "camera", id],
    queryFn: () => getCamera(id as string),
    enabled: id !== null,
    ...CATALOGUE,
  });
}

export function useLensDetail(id: string | null) {
  return useQuery({
    queryKey: ["catalogue", "lens", id],
    queryFn: () => getLens(id as string),
    enabled: id !== null,
    ...CATALOGUE,
  });
}

/** The signed-in user's kits. Cleared with the rest of the cache on sign-out. */
export function useKits() {
  return useQuery({ queryKey: kitsQueryKey, queryFn: listKits });
}

function useKitMutation<V, R>(fn: (v: V) => Promise<R>) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: fn,
    retry: false,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: kitsQueryKey }),
  });
}

export function useCreateKit() {
  return useKitMutation((body: KitRequest) => createKit(body));
}

export function useReplaceKit() {
  return useKitMutation(({ id, body }: { id: string; body: KitRequest }) => replaceKit(id, body));
}

export function useDeleteKit() {
  return useKitMutation((id: string) => deleteKit(id));
}

export function useMakeDefaultKit() {
  return useKitMutation((id: string) => makeDefaultKit(id));
}
