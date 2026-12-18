import type { EquipmentChoice } from "@/features/recommendations/equipment";
import type { KitRequest } from "./kit";
import type { Kit } from "./schemas";

/**
 * Moving gear entered in this browser (Phase 5) to the account (PHASE-4-PLAN §6.3, S9). Offered
 * only when the browser holds the user's own camera and lens, the account's kits loaded and there
 * are none, and the user hasn't declined in this browser.
 */
export const MOVE_DECLINED_KEY = "scenesense.equipment.move-declined.v1";
export const MOVED_KIT_NAME = "My camera";

export function shouldOfferMove(input: {
  stored: EquipmentChoice | null;
  kits: Kit[] | undefined;
  declined: boolean;
}): boolean {
  return (
    input.stored?.kind === "custom" &&
    input.kits !== undefined &&
    input.kits.length === 0 &&
    !input.declined
  );
}

export function movedKitRequest(stored: Extract<EquipmentChoice, { kind: "custom" }>): KitRequest {
  return {
    nickname: MOVED_KIT_NAME,
    camera: { userEntered: stored.equipment.camera },
    lenses: [{ userEntered: stored.equipment.lens }],
    isDefault: true,
  };
}

export function readMoveDeclined(): boolean {
  try {
    return window.localStorage.getItem(MOVE_DECLINED_KEY) === "true";
  } catch {
    return false;
  }
}

export function declineMove(): void {
  window.localStorage.setItem(MOVE_DECLINED_KEY, "true");
}
