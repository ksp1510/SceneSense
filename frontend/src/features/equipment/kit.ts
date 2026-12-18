import { isApiError } from "@/lib/api/errors";
import type { CustomEquipment } from "@/features/recommendations/equipment";
import type { Kit } from "./schemas";

/**
 * A kit being added or edited (PHASE-4-PLAN §14.1 S1). A catalogue camera takes catalogue lenses
 * that fit it and lenses the user describes; a camera the user describes comes with its one
 * described lens, as the API checks.
 */
export type CameraDraft =
  { kind: "catalogue"; id: string } | { kind: "own"; equipment: CustomEquipment };

export type LensDraft =
  { kind: "catalogue"; id: string } | { kind: "own"; lens: CustomEquipment["lens"] };

export interface KitDraft {
  nickname: string;
  camera: CameraDraft | null;
  lenses: LensDraft[];
}

export const MAX_NICKNAME = 40;
export const MAX_LENSES = 10;

type Part<T> = { catalogueId: string } | { userEntered: T };

/** Body of `POST /equipment` and `PUT /equipment/{id}`. */
export interface KitRequest {
  nickname: string;
  camera: Part<CustomEquipment["camera"]>;
  lenses: Part<CustomEquipment["lens"]>[];
  isDefault?: boolean;
}

export const EMPTY_DRAFT: KitDraft = { nickname: "", camera: null, lenses: [] };

/** The lenses the kit will hold: a described camera brings its own lens. */
export function draftLenses(draft: KitDraft): LensDraft[] {
  return draft.camera?.kind === "own"
    ? [{ kind: "own", lens: draft.camera.equipment.lens }]
    : draft.lenses;
}

/** What's still missing, in the order the editor asks for it; empty when the draft can be saved. */
export function draftProblems(draft: KitDraft): { field: string; message: string }[] {
  const problems: { field: string; message: string }[] = [];
  const nickname = draft.nickname.trim();
  if (!draft.camera) {
    problems.push({ field: "camera", message: "Choose a camera." });
  } else if (draftLenses(draft).length === 0) {
    problems.push({ field: "lenses", message: "Add at least one lens." });
  } else if (draftLenses(draft).length > MAX_LENSES) {
    problems.push({ field: "lenses", message: `A kit can hold up to ${MAX_LENSES} lenses.` });
  }
  if (nickname === "") {
    problems.push({ field: "nickname", message: "Give this kit a name." });
  } else if (nickname.length > MAX_NICKNAME) {
    problems.push({
      field: "nickname",
      message: `The name must be at most ${MAX_NICKNAME} characters.`,
    });
  }
  return problems;
}

export function toKitRequest(draft: KitDraft): KitRequest {
  if (!draft.camera) {
    throw new Error("A kit needs a camera.");
  }
  const camera: KitRequest["camera"] =
    draft.camera.kind === "catalogue"
      ? { catalogueId: draft.camera.id }
      : { userEntered: draft.camera.equipment.camera };
  return {
    nickname: draft.nickname.trim(),
    camera,
    lenses: draftLenses(draft).map((l) =>
      l.kind === "catalogue" ? { catalogueId: l.id } : { userEntered: l.lens },
    ),
  };
}

/** A saved kit as a draft, to edit it. A part that isn't offered here is left out. */
export function kitToDraft(kit: Kit): KitDraft {
  if (kit.camera.userEntered) {
    const lens = kit.lenses[0]?.userEntered;
    return {
      nickname: kit.nickname,
      camera: lens ? { kind: "own", equipment: { camera: kit.camera.userEntered, lens } } : null,
      lenses: [],
    };
  }
  return {
    nickname: kit.nickname,
    camera: kit.camera.catalogueId ? { kind: "catalogue", id: kit.camera.catalogueId } : null,
    lenses: kit.lenses.flatMap((l): LensDraft[] =>
      l.catalogueId
        ? [{ kind: "catalogue", id: l.catalogueId }]
        : l.userEntered
          ? [{ kind: "own", lens: l.userEntered }]
          : [],
    ),
  };
}

/** The message to show for a failed save: the field's own message when there is one. */
export function saveErrorMessage(error: unknown): string {
  if (isApiError(error)) {
    return error.fieldErrors?.[0]?.message ?? error.message;
  }
  return "Something went wrong. Please try again.";
}

/**
 * Where a failed save's message belongs: on the name (a duplicate), on a part (`camera`,
 * `lenses[i]`), or for the whole form (anything else, such as the kit limit or a rate limit).
 */
export function saveErrorTarget(error: unknown): "nickname" | "camera" | "lenses" | "form" {
  if (!isApiError(error)) {
    return "form";
  }
  if (error.code === "CONFLICT" && /already have equipment called/.test(error.message)) {
    return "nickname";
  }
  const field = error.fieldErrors?.[0]?.field ?? "";
  if (field === "nickname") return "nickname";
  if (field === "camera" || field.startsWith("camera.")) return "camera";
  if (field.startsWith("lenses")) return "lenses";
  return "form";
}
