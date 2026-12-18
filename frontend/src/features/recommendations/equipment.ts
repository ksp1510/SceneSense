import { z } from "zod";
import {
  SENSOR_FORMAT,
  STABILISATION_PRESENCE,
  type GenericProfile,
  type SensorFormat,
  type StabilisationPresence,
} from "./schemas";

/**
 * The user's equipment choice (PHASE-5-PLAN S3, PHASE-4-PLAN §14.1 S8): a generic profile, their
 * own camera and lens kept in this browser, or a lens of one of their saved kits. The choice is
 * kept in this browser and sent with each recommendation request.
 */

const stabilisation = z.object({
  presence: z.enum(STABILISATION_PRESENCE),
  ratedStops: z.number().positive().nullable(),
});

const customEquipment = z.object({
  camera: z.object({
    name: z.string().nullable(),
    sensorFormat: z.enum(SENSOR_FORMAT),
    isoMinimum: z.number().positive(),
    isoMaximum: z.number().positive(),
    slowestShutterSeconds: z.number().positive(),
    fastestShutterSeconds: z.number().positive(),
    stabilisation,
    faceEyeDetection: z.boolean(),
    animalDetection: z.boolean(),
    tracking: z.boolean(),
    spotMetering: z.boolean(),
    bracketing: z.boolean(),
  }),
  lens: z.object({
    name: z.string().nullable(),
    focalLengthMinimumMm: z.number().positive(),
    focalLengthMaximumMm: z.number().positive(),
    maximumApertureWide: z.number().positive(),
    maximumApertureTele: z.number().positive(),
    minimumAperture: z.number().positive(),
    stabilisation,
  }),
});

export const equipmentChoiceSchema = z.discriminatedUnion("kind", [
  z.object({ kind: z.literal("generic"), profileId: z.string().min(1) }),
  z.object({ kind: z.literal("custom"), equipment: customEquipment }),
  z.object({
    kind: z.literal("saved"),
    equipmentId: z.string().min(1),
    lensIndex: z.number().int().min(0),
  }),
]);

export type CustomEquipment = z.infer<typeof customEquipment>;
export type EquipmentChoice = z.infer<typeof equipmentChoiceSchema>;

/** What the API's `equipment` field takes. */
export type EquipmentRequest =
  { genericProfileId: string } | CustomEquipment | { savedEquipmentId: string; lensIndex: number };

export function toEquipmentRequest(choice: EquipmentChoice): EquipmentRequest {
  switch (choice.kind) {
    case "generic":
      return { genericProfileId: choice.profileId };
    case "custom":
      return choice.equipment;
    case "saved":
      return { savedEquipmentId: choice.equipmentId, lensIndex: choice.lensIndex };
  }
}

/** A saved kit lens's focal range, as the kit list gives it. */
export interface SavedLensRange {
  equipmentId: string;
  lensIndex: number;
  minimum: number | null;
  maximum: number | null;
}

/** The focal range the user can pick from, for the chosen equipment. */
export function focalRange(
  choice: EquipmentChoice,
  profiles: GenericProfile[] | undefined,
  savedLenses: SavedLensRange[] = [],
): { minimum: number; maximum: number } | null {
  if (choice.kind === "custom") {
    const { lens } = choice.equipment;
    return { minimum: lens.focalLengthMinimumMm, maximum: lens.focalLengthMaximumMm };
  }
  if (choice.kind === "saved") {
    const lens = savedLenses.find(
      (l) => l.equipmentId === choice.equipmentId && l.lensIndex === choice.lensIndex,
    );
    return lens && lens.minimum !== null && lens.maximum !== null
      ? { minimum: lens.minimum, maximum: lens.maximum }
      : null;
  }
  const profile = profiles?.find((p) => p.id === choice.profileId);
  return profile
    ? { minimum: profile.lens.focalLengthMinimumMm, maximum: profile.lens.focalLengthMaximumMm }
    : null;
}

// ---- The form for entering one's own gear. Values are strings, as inputs hold them. ----

const number = (label: string, min: number, max: number) =>
  z
    .string()
    .trim()
    .min(1, `${label} is required.`)
    .refine((v) => Number.isFinite(Number(v)), `${label} must be a number.`)
    .refine((v) => Number(v) >= min && Number(v) <= max, `${label} must be ${min} to ${max}.`);

const optionalStops = z
  .string()
  .trim()
  .refine(
    (v) => v === "" || (Number(v) >= 0.5 && Number(v) <= 10),
    "Rated stops must be 0.5 to 10.",
  );

/** Mirrors the API's checks (CreateRecommendationRequest) so most errors show before sending. */
export const customEquipmentFormSchema = z
  .object({
    cameraName: z.string().trim().max(80, "Name must be at most 80 characters."),
    sensorFormat: z.enum(SENSOR_FORMAT),
    isoMinimum: z.string(),
    isoMaximum: z.string(),
    slowestShutterSeconds: z.string(),
    fastestShutterSeconds: z.string(),
    bodyStabilisation: z.enum(STABILISATION_PRESENCE),
    bodyStabilisationStops: optionalStops,
    faceEyeDetection: z.boolean(),
    animalDetection: z.boolean(),
    tracking: z.boolean(),
    spotMetering: z.boolean(),
    bracketing: z.boolean(),
    lensName: z.string().trim().max(80, "Name must be at most 80 characters."),
    focalLengthMinimumMm: number("Shortest focal length", 1, 2000),
    focalLengthMaximumMm: number("Longest focal length", 1, 2000),
    maximumApertureWide: number("Widest aperture", 0.7, 32),
    maximumApertureTele: number("Widest aperture at the long end", 0.7, 32),
    minimumAperture: number("Narrowest aperture", 2, 64),
    lensStabilisation: z.enum(STABILISATION_PRESENCE),
    lensStabilisationStops: optionalStops,
  })
  .refine((v) => Number(v.isoMaximum) >= Number(v.isoMinimum), {
    path: ["isoMaximum"],
    message: "Highest ISO must be at least the lowest ISO.",
  })
  .refine((v) => Number(v.focalLengthMaximumMm) >= Number(v.focalLengthMinimumMm), {
    path: ["focalLengthMaximumMm"],
    message: "The longest focal length must be at least the shortest.",
  })
  .refine((v) => Number(v.maximumApertureTele) >= Number(v.maximumApertureWide), {
    path: ["maximumApertureTele"],
    message: "This can't be wider than the widest aperture at the short end.",
  })
  .refine((v) => Number(v.minimumAperture) > Number(v.maximumApertureTele), {
    path: ["minimumAperture"],
    message: "The narrowest aperture must be narrower than the widest.",
  })
  .refine((v) => v.bodyStabilisation === "YES" || v.bodyStabilisationStops === "", {
    path: ["bodyStabilisationStops"],
    message: "Rated stops apply only to a stabilised body.",
  })
  .refine((v) => v.lensStabilisation === "YES" || v.lensStabilisationStops === "", {
    path: ["lensStabilisationStops"],
    message: "Rated stops apply only to a stabilised lens.",
  });

export type CustomEquipmentForm = z.infer<typeof customEquipmentFormSchema>;

/** A lens on its own, for a catalogue camera with a lens the catalogue doesn't list. */
export const ownLensFormSchema = z
  .object({
    lensName: z.string().trim().max(80, "Name must be at most 80 characters."),
    focalLengthMinimumMm: number("Shortest focal length", 1, 2000),
    focalLengthMaximumMm: number("Longest focal length", 1, 2000),
    maximumApertureWide: number("Widest aperture", 0.7, 32),
    maximumApertureTele: number("Widest aperture at the long end", 0.7, 32),
    minimumAperture: number("Narrowest aperture", 2, 64),
    lensStabilisation: z.enum(STABILISATION_PRESENCE),
    lensStabilisationStops: optionalStops,
  })
  .refine((v) => Number(v.focalLengthMaximumMm) >= Number(v.focalLengthMinimumMm), {
    path: ["focalLengthMaximumMm"],
    message: "The longest focal length must be at least the shortest.",
  })
  .refine((v) => Number(v.maximumApertureTele) >= Number(v.maximumApertureWide), {
    path: ["maximumApertureTele"],
    message: "This can't be wider than the widest aperture at the short end.",
  })
  .refine((v) => Number(v.minimumAperture) > Number(v.maximumApertureTele), {
    path: ["minimumAperture"],
    message: "The narrowest aperture must be narrower than the widest.",
  })
  .refine((v) => v.lensStabilisation === "YES" || v.lensStabilisationStops === "", {
    path: ["lensStabilisationStops"],
    message: "Rated stops apply only to a stabilised lens.",
  });

export type OwnLensForm = z.infer<typeof ownLensFormSchema>;

export const EMPTY_OWN_LENS_FORM: OwnLensForm = {
  lensName: "",
  focalLengthMinimumMm: "",
  focalLengthMaximumMm: "",
  maximumApertureWide: "",
  maximumApertureTele: "",
  minimumAperture: "",
  lensStabilisation: "UNKNOWN",
  lensStabilisationStops: "",
};

export function ownLensFormToLens(form: OwnLensForm): CustomEquipment["lens"] {
  return {
    name: form.lensName.trim() === "" ? null : form.lensName.trim(),
    focalLengthMinimumMm: Number(form.focalLengthMinimumMm),
    focalLengthMaximumMm: Number(form.focalLengthMaximumMm),
    maximumApertureWide: Number(form.maximumApertureWide),
    maximumApertureTele: Number(form.maximumApertureTele),
    minimumAperture: Number(form.minimumAperture),
    stabilisation: {
      presence: form.lensStabilisation,
      ratedStops:
        form.lensStabilisation === "YES" && form.lensStabilisationStops.trim() !== ""
          ? Number(form.lensStabilisationStops)
          : null,
    },
  };
}

const stopsOrNull = (v: string) => (v.trim() === "" ? null : Number(v));
const textOrNull = (v: string) => (v.trim() === "" ? null : v.trim());

export function formToCustomEquipment(form: CustomEquipmentForm): CustomEquipment {
  return {
    camera: {
      name: textOrNull(form.cameraName),
      sensorFormat: form.sensorFormat,
      isoMinimum: Number(form.isoMinimum),
      isoMaximum: Number(form.isoMaximum),
      slowestShutterSeconds: Number(form.slowestShutterSeconds),
      fastestShutterSeconds: Number(form.fastestShutterSeconds),
      stabilisation: {
        presence: form.bodyStabilisation,
        ratedStops:
          form.bodyStabilisation === "YES" ? stopsOrNull(form.bodyStabilisationStops) : null,
      },
      faceEyeDetection: form.faceEyeDetection,
      animalDetection: form.animalDetection,
      tracking: form.tracking,
      spotMetering: form.spotMetering,
      bracketing: form.bracketing,
    },
    lens: {
      name: textOrNull(form.lensName),
      focalLengthMinimumMm: Number(form.focalLengthMinimumMm),
      focalLengthMaximumMm: Number(form.focalLengthMaximumMm),
      maximumApertureWide: Number(form.maximumApertureWide),
      maximumApertureTele: Number(form.maximumApertureTele),
      minimumAperture: Number(form.minimumAperture),
      stabilisation: {
        presence: form.lensStabilisation,
        ratedStops:
          form.lensStabilisation === "YES" ? stopsOrNull(form.lensStabilisationStops) : null,
      },
    },
  };
}

export function customEquipmentToForm(e: CustomEquipment): CustomEquipmentForm {
  return {
    cameraName: e.camera.name ?? "",
    sensorFormat: e.camera.sensorFormat,
    isoMinimum: String(e.camera.isoMinimum),
    isoMaximum: String(e.camera.isoMaximum),
    slowestShutterSeconds: String(e.camera.slowestShutterSeconds),
    fastestShutterSeconds: String(e.camera.fastestShutterSeconds),
    bodyStabilisation: e.camera.stabilisation.presence,
    bodyStabilisationStops: e.camera.stabilisation.ratedStops?.toString() ?? "",
    faceEyeDetection: e.camera.faceEyeDetection,
    animalDetection: e.camera.animalDetection,
    tracking: e.camera.tracking,
    spotMetering: e.camera.spotMetering,
    bracketing: e.camera.bracketing,
    lensName: e.lens.name ?? "",
    focalLengthMinimumMm: String(e.lens.focalLengthMinimumMm),
    focalLengthMaximumMm: String(e.lens.focalLengthMaximumMm),
    maximumApertureWide: String(e.lens.maximumApertureWide),
    maximumApertureTele: String(e.lens.maximumApertureTele),
    minimumAperture: String(e.lens.minimumAperture),
    lensStabilisation: e.lens.stabilisation.presence,
    lensStabilisationStops: e.lens.stabilisation.ratedStops?.toString() ?? "",
  };
}

/** A generic profile as a starting point for the user's own gear. Names are left for the user. */
export function genericProfileToForm(p: GenericProfile): CustomEquipmentForm {
  return {
    cameraName: "",
    sensorFormat: p.camera.sensorFormat as SensorFormat,
    isoMinimum: String(p.camera.isoMinimum),
    isoMaximum: String(p.camera.isoMaximum),
    slowestShutterSeconds: String(p.camera.slowestShutterSeconds),
    fastestShutterSeconds: String(p.camera.fastestShutterSeconds),
    bodyStabilisation: p.camera.stabilisation.presence as StabilisationPresence,
    bodyStabilisationStops: p.camera.stabilisation.ratedStops?.toString() ?? "",
    faceEyeDetection: p.camera.focusAreas.includes("FACE_EYE_DETECTION"),
    animalDetection: p.camera.focusAreas.includes("ANIMAL_DETECTION"),
    tracking: p.camera.focusAreas.includes("TRACKING"),
    spotMetering: p.camera.meteringModes.includes("SPOT"),
    bracketing: p.camera.supportsBracketing,
    lensName: "",
    focalLengthMinimumMm: String(p.lens.focalLengthMinimumMm),
    focalLengthMaximumMm: String(p.lens.focalLengthMaximumMm),
    maximumApertureWide: String(p.lens.maximumApertureWide),
    maximumApertureTele: String(p.lens.maximumApertureTele),
    minimumAperture: String(p.lens.minimumAperture),
    lensStabilisation: p.lens.stabilisation.presence as StabilisationPresence,
    lensStabilisationStops: p.lens.stabilisation.ratedStops?.toString() ?? "",
  };
}

// ---- Storage in this browser ----

export const STORAGE_KEY = "scenesense.equipment.v1";
const CHANGE_EVENT = "scenesense:equipment-changed";

/** The saved value as stored, for change detection; null when nothing is saved. */
export function readStoredEquipment(): string | null {
  if (typeof window === "undefined") {
    return null;
  }
  try {
    return window.localStorage.getItem(STORAGE_KEY);
  } catch {
    return null;
  }
}

/** The stored choice, or null when none is saved or the saved value is unreadable. */
export function parseEquipmentChoice(raw: string | null): EquipmentChoice | null {
  if (!raw) {
    return null;
  }
  try {
    const parsed = equipmentChoiceSchema.safeParse(JSON.parse(raw));
    return parsed.success ? parsed.data : null;
  } catch {
    return null;
  }
}

export function saveEquipmentChoice(choice: EquipmentChoice): void {
  window.localStorage.setItem(STORAGE_KEY, JSON.stringify(equipmentChoiceSchema.parse(choice)));
  window.dispatchEvent(new Event(CHANGE_EVENT));
}

/** Forgets the choice, e.g. when the saved kit it names is gone. */
export function clearEquipmentChoice(): void {
  window.localStorage.removeItem(STORAGE_KEY);
  window.dispatchEvent(new Event(CHANGE_EVENT));
}

export function subscribeToEquipmentChoice(onChange: () => void): () => void {
  const onStorage = (event: StorageEvent) => {
    if (event.key === STORAGE_KEY) {
      onChange();
    }
  };
  window.addEventListener("storage", onStorage);
  window.addEventListener(CHANGE_EVENT, onChange);
  return () => {
    window.removeEventListener("storage", onStorage);
    window.removeEventListener(CHANGE_EVENT, onChange);
  };
}
