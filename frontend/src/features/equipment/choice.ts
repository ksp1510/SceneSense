import type { EquipmentChoice, SavedLensRange } from "@/features/recommendations/equipment";
import { isApiError } from "@/lib/api/errors";
import type { Kit, KitLens } from "./schemas";

/**
 * Which equipment the results screen uses (PHASE-4-PLAN §14.1 S8): the choice remembered in this
 * browser, if it is still usable; otherwise the account's default kit; otherwise none, and the
 * user picks one.
 */
export function effectiveChoice(
  stored: EquipmentChoice | null,
  kits: Kit[] | undefined,
): EquipmentChoice | null {
  if (stored && stored.kind !== "saved") {
    return stored;
  }
  if (!kits) {
    // Kits still loading or unavailable: a remembered kit is tried, and fails clearly if gone.
    return stored;
  }
  if (stored && savedLens(kits, stored.equipmentId, stored.lensIndex)?.available) {
    return stored;
  }
  const kit = kits.find((k) => k.isDefault);
  const lens = kit?.camera.available ? kit.lenses.find((l) => l.available) : undefined;
  return kit && lens ? { kind: "saved", equipmentId: kit.id, lensIndex: lens.index } : null;
}

export function savedLens(
  kits: Kit[],
  equipmentId: string,
  lensIndex: number,
): KitLens | undefined {
  return kits.find((k) => k.id === equipmentId)?.lenses.find((l) => l.index === lensIndex);
}

/** Each saved lens's focal range, for the focal-length field. */
export function savedLensRanges(kits: Kit[] | undefined): SavedLensRange[] {
  return (kits ?? []).flatMap((k) =>
    k.lenses.map((l) => ({
      equipmentId: k.id,
      lensIndex: l.index,
      minimum: l.focalLengthMinimumMm,
      maximum: l.focalLengthMaximumMm,
    })),
  );
}

/** A recommendation failed because the saved kit it named is gone or changed: forget it. */
export function isStaleSavedChoice(error: unknown): boolean {
  if (!isApiError(error)) {
    return false;
  }
  if (error.code === "RESOURCE_NOT_FOUND" && /equipment/i.test(error.message)) {
    return true;
  }
  return (
    error.code === "VALIDATION_FAILED" &&
    (error.fieldErrors ?? []).some(
      (f) => f.field === "equipment.lensIndex" || f.field === "equipment.savedEquipmentId",
    )
  );
}

// ---- The picker's options, as select values ----

export function choiceValue(choice: EquipmentChoice | null): string {
  if (!choice) return "";
  switch (choice.kind) {
    case "generic":
      return `generic:${choice.profileId}`;
    case "custom":
      return "custom";
    case "saved":
      return `saved:${choice.equipmentId}:${choice.lensIndex}`;
  }
}

/** The choice a picker value stands for; `custom` needs the browser's stored gear. */
export function parseChoiceValue(
  value: string,
  storedCustom: EquipmentChoice | null,
): EquipmentChoice | null {
  if (value.startsWith("generic:")) {
    return { kind: "generic", profileId: value.slice("generic:".length) };
  }
  if (value.startsWith("saved:")) {
    const [, equipmentId, index] = value.split(":");
    const lensIndex = Number(index);
    return equipmentId && Number.isInteger(lensIndex)
      ? { kind: "saved", equipmentId, lensIndex }
      : null;
  }
  if (value === "custom" && storedCustom?.kind === "custom") {
    return storedCustom;
  }
  return null;
}
