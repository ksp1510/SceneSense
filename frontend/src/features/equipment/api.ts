import { z } from "zod";
import { apiRequest } from "@/lib/api/client";
import type { KitRequest } from "./kit";
import {
  cameraSummarySchema,
  catalogueDetailSchema,
  kitSchema,
  lensSummarySchema,
  manufacturerSchema,
  type CameraSummary,
  type CameraType,
  type CatalogueDetail,
  type Kit,
  type LensSummary,
  type Manufacturer,
} from "./schemas";

export function getManufacturers(): Promise<Manufacturer[]> {
  return apiRequest("/manufacturers", { schema: z.array(manufacturerSchema) });
}

export interface CameraQuery {
  manufacturer?: string;
  type?: CameraType;
  q?: string;
}

export function getCameras(query: CameraQuery): Promise<CameraSummary[]> {
  const params = new URLSearchParams();
  if (query.manufacturer) params.set("manufacturer", query.manufacturer);
  if (query.type) params.set("type", query.type);
  if (query.q?.trim()) params.set("q", query.q.trim());
  const search = params.toString();
  return apiRequest(`/cameras${search ? `?${search}` : ""}`, {
    schema: z.array(cameraSummarySchema),
  });
}

/** Lenses that fit this body natively, with whether it crops for each. */
export function getLensesFor(cameraId: string): Promise<LensSummary[]> {
  return apiRequest(`/lenses?cameraId=${encodeURIComponent(cameraId)}`, {
    schema: z.array(lensSummarySchema),
  });
}

export function getCamera(id: string): Promise<CatalogueDetail> {
  return apiRequest(`/cameras/${encodeURIComponent(id)}`, { schema: catalogueDetailSchema });
}

export function getLens(id: string): Promise<CatalogueDetail> {
  return apiRequest(`/lenses/${encodeURIComponent(id)}`, { schema: catalogueDetailSchema });
}

export function listKits(): Promise<Kit[]> {
  return apiRequest("/equipment", { schema: z.array(kitSchema) });
}

export function createKit(body: KitRequest): Promise<Kit> {
  return apiRequest("/equipment", { method: "POST", body, schema: kitSchema });
}

export function replaceKit(id: string, body: KitRequest): Promise<Kit> {
  return apiRequest(`/equipment/${encodeURIComponent(id)}`, {
    method: "PUT",
    body,
    schema: kitSchema,
  });
}

export function deleteKit(id: string): Promise<void> {
  return apiRequest(`/equipment/${encodeURIComponent(id)}`, { method: "DELETE" });
}

export function makeDefaultKit(id: string): Promise<Kit> {
  return apiRequest(`/equipment/${encodeURIComponent(id)}/default`, {
    method: "PUT",
    schema: kitSchema,
  });
}
