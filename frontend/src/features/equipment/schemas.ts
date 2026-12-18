import { z } from "zod";
import type { CustomEquipment } from "@/features/recommendations/equipment";
import { SENSOR_FORMAT, STABILISATION_PRESENCE } from "@/features/recommendations/schemas";

/**
 * The catalogue and saved-equipment APIs (docs/API-SPECIFICATION.md#saved-equipment and
 * #camera-and-lens-catalogue). Specifications come from the backend's catalogue; the web app only
 * shows them.
 */

export const CAMERA_TYPE = ["DSLR", "MIRRORLESS", "COMPACT", "BRIDGE"] as const;
export type CameraType = (typeof CAMERA_TYPE)[number];

export const PART_SOURCE = [
  "MANUFACTURER_VERIFIED",
  "MANUFACTURER_UNVERIFIED",
  "USER_INPUT",
] as const;
export type PartSource = (typeof PART_SOURCE)[number];

export const manufacturerSchema = z.object({ id: z.string(), name: z.string() });
export type Manufacturer = z.infer<typeof manufacturerSchema>;

const verificationSchema = z.object({
  status: z.enum(["VERIFIED", "UNVERIFIED"]),
  verifiedOn: z.string().nullable(),
  retired: z.boolean(),
});
export type Verification = z.infer<typeof verificationSchema>;

const sourceSchema = z.object({
  key: z.string(),
  url: z.string(),
  title: z.string(),
  documentVersion: z.string().nullable(),
  region: z.string().nullable(),
  retrievedOn: z.string().nullable(),
});
export type CatalogueSource = z.infer<typeof sourceSchema>;

export const cameraSummarySchema = z.object({
  id: z.string(),
  manufacturer: z.string(),
  manufacturerName: z.string(),
  model: z.string(),
  type: z.enum(CAMERA_TYPE),
  sensorFormat: z.enum(SENSOR_FORMAT),
  lensMount: z.string().nullable(),
  builtInLensId: z.string().nullable(),
  verification: verificationSchema,
});
export type CameraSummary = z.infer<typeof cameraSummarySchema>;

export const lensSummarySchema = z.object({
  id: z.string(),
  manufacturer: z.string(),
  manufacturerName: z.string(),
  model: z.string(),
  lensMount: z.string(),
  coverage: z.enum(SENSOR_FORMAT),
  focalLengthMinimumMm: z.number(),
  focalLengthMaximumMm: z.number(),
  maximumApertureWide: z.number(),
  maximumApertureTele: z.number(),
  cropMode: z.boolean().nullable(),
  verification: verificationSchema,
});
export type LensSummary = z.infer<typeof lensSummarySchema>;

/** Only what the app shows of a body's or lens's detail: its sources and verification. */
export const catalogueDetailSchema = z.object({
  id: z.string(),
  manufacturerName: z.string(),
  model: z.string(),
  sources: z.array(sourceSchema),
  verification: verificationSchema,
});
export type CatalogueDetail = z.infer<typeof catalogueDetailSchema>;

const stabilisationIn = z
  .object({
    presence: z.enum(STABILISATION_PRESENCE),
    ratedStops: z.number().nullable(),
  })
  .nullable();

const toStabilisation = (s: z.infer<typeof stabilisationIn>) =>
  s ?? { presence: "UNKNOWN" as const, ratedStops: null };

/**
 * A camera as the server returns what the user entered. Optional fields come back null; they are
 * normalised to the app's own shape (a missing flag means the camera doesn't have it, as the API
 * treats it).
 */
export const userEnteredCameraSchema = z
  .object({
    name: z.string().nullable(),
    sensorFormat: z.enum(SENSOR_FORMAT),
    cropFactor: z.number().nullable(),
    isoMinimum: z.number(),
    isoMaximum: z.number(),
    slowestShutterSeconds: z.number(),
    fastestShutterSeconds: z.number(),
    stabilisation: stabilisationIn,
    faceEyeDetection: z.boolean().nullable(),
    animalDetection: z.boolean().nullable(),
    tracking: z.boolean().nullable(),
    spotMetering: z.boolean().nullable(),
    bracketing: z.boolean().nullable(),
  })
  .transform((c): CustomEquipment["camera"] => ({
    name: c.name,
    sensorFormat: c.sensorFormat,
    isoMinimum: c.isoMinimum,
    isoMaximum: c.isoMaximum,
    slowestShutterSeconds: c.slowestShutterSeconds,
    fastestShutterSeconds: c.fastestShutterSeconds,
    stabilisation: toStabilisation(c.stabilisation),
    faceEyeDetection: c.faceEyeDetection ?? false,
    animalDetection: c.animalDetection ?? false,
    tracking: c.tracking ?? false,
    spotMetering: c.spotMetering ?? false,
    bracketing: c.bracketing ?? false,
  }));

export const userEnteredLensSchema = z
  .object({
    name: z.string().nullable(),
    focalLengthMinimumMm: z.number(),
    focalLengthMaximumMm: z.number(),
    maximumApertureWide: z.number(),
    maximumApertureTele: z.number(),
    minimumAperture: z.number(),
    stabilisation: stabilisationIn,
  })
  .transform((l): CustomEquipment["lens"] => ({
    ...l,
    stabilisation: toStabilisation(l.stabilisation),
  }));

export const kitSchema = z.object({
  id: z.string(),
  nickname: z.string(),
  isDefault: z.boolean(),
  camera: z.object({
    catalogueId: z.string().nullable(),
    userEntered: userEnteredCameraSchema.nullable(),
    name: z.string().nullable(),
    source: z.enum(PART_SOURCE).nullable(),
    available: z.boolean(),
  }),
  lenses: z.array(
    z.object({
      index: z.number(),
      catalogueId: z.string().nullable(),
      userEntered: userEnteredLensSchema.nullable(),
      name: z.string().nullable(),
      source: z.enum(PART_SOURCE).nullable(),
      available: z.boolean(),
      cropMode: z.boolean(),
      focalLengthMinimumMm: z.number().nullable(),
      focalLengthMaximumMm: z.number().nullable(),
    }),
  ),
  catalogueVersionAtSave: z.number(),
  createdAt: z.string(),
  updatedAt: z.string(),
});
export type Kit = z.infer<typeof kitSchema>;
export type KitLens = Kit["lenses"][number];
