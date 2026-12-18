import { describe, expect, it } from "vitest";
import { ApiError } from "@/lib/api/errors";
import { testKit } from "@/test/fixtures";
import type { EquipmentChoice } from "@/features/recommendations/equipment";
import { choiceValue, effectiveChoice, isStaleSavedChoice, parseChoiceValue } from "./choice";
import { draftProblems, kitToDraft, saveErrorTarget, toKitRequest, type KitDraft } from "./kit";
import { movedKitRequest, shouldOfferMove } from "./move";
import { kitSchema, type Kit } from "./schemas";

const kit = kitSchema.parse(testKit);
const custom: Extract<EquipmentChoice, { kind: "custom" }> = {
  kind: "custom",
  equipment: {
    camera: {
      name: "My body",
      sensorFormat: "APS_C",
      isoMinimum: 100,
      isoMaximum: 25600,
      slowestShutterSeconds: 30,
      fastestShutterSeconds: 1 / 4000,
      stabilisation: { presence: "UNKNOWN", ratedStops: null },
      faceEyeDetection: false,
      animalDetection: false,
      tracking: false,
      spotMetering: true,
      bracketing: false,
    },
    lens: {
      name: null,
      focalLengthMinimumMm: 18,
      focalLengthMaximumMm: 55,
      maximumApertureWide: 3.5,
      maximumApertureTele: 5.6,
      minimumAperture: 22,
      stabilisation: { presence: "YES", ratedStops: 3 },
    },
  },
};

const apiError = (
  code: ConstructorParameters<typeof ApiError>[0]["code"],
  message: string,
  fields: { field: string; message: string }[] = [],
) => new ApiError({ status: 400, code, message, fieldErrors: fields, traceId: null });

describe("kit schema", () => {
  it("normalises what the server returns for values the user left out", () => {
    const lens = kit.lenses[1].userEntered;
    expect(lens?.stabilisation).toEqual({ presence: "UNKNOWN", ratedStops: null });
  });
});

describe("effectiveChoice (S8)", () => {
  const second: Kit = { ...kit, id: "kit-2", isDefault: false };

  it("keeps a remembered generic or own choice", () => {
    const generic: EquipmentChoice = { kind: "generic", profileId: "aps-c-kit-zoom" };
    expect(effectiveChoice(generic, [kit])).toBe(generic);
    expect(effectiveChoice(custom, [])).toBe(custom);
  });

  it("keeps a remembered kit lens that is still usable", () => {
    const stored: EquipmentChoice = { kind: "saved", equipmentId: "kit-2", lensIndex: 1 };
    expect(effectiveChoice(stored, [kit, second])).toBe(stored);
  });

  it("falls back to the default kit's first usable lens", () => {
    const gone: EquipmentChoice = { kind: "saved", equipmentId: "deleted", lensIndex: 0 };
    expect(effectiveChoice(gone, [second, kit])).toEqual({
      kind: "saved",
      equipmentId: "kit-1",
      lensIndex: 0,
    });
    const firstUnavailable: Kit = {
      ...kit,
      lenses: [{ ...kit.lenses[0], available: false }, kit.lenses[1]],
    };
    expect(effectiveChoice(null, [firstUnavailable])).toEqual({
      kind: "saved",
      equipmentId: "kit-1",
      lensIndex: 1,
    });
  });

  it("has no choice without a usable default", () => {
    expect(effectiveChoice(null, [second])).toBeNull();
    expect(
      effectiveChoice(null, [{ ...kit, camera: { ...kit.camera, available: false } }]),
    ).toBeNull();
    expect(effectiveChoice(null, undefined)).toBeNull();
  });

  it("tries a remembered kit while the kit list is unavailable", () => {
    const stored: EquipmentChoice = { kind: "saved", equipmentId: "kit-9", lensIndex: 0 };
    expect(effectiveChoice(stored, undefined)).toBe(stored);
  });
});

describe("picker values", () => {
  it("round-trips each kind of choice", () => {
    const saved: EquipmentChoice = { kind: "saved", equipmentId: "kit-1", lensIndex: 2 };
    expect(parseChoiceValue(choiceValue(saved), null)).toEqual(saved);
    const generic: EquipmentChoice = { kind: "generic", profileId: "aps-c-kit-zoom" };
    expect(parseChoiceValue(choiceValue(generic), null)).toEqual(generic);
    expect(parseChoiceValue("custom", custom)).toBe(custom);
    expect(parseChoiceValue("custom", null)).toBeNull();
    expect(parseChoiceValue("saved:kit-1:x", null)).toBeNull();
  });
});

describe("isStaleSavedChoice", () => {
  it("recognises a missing kit or a lens position that no longer exists", () => {
    expect(isStaleSavedChoice(apiError("RESOURCE_NOT_FOUND", "Saved equipment not found."))).toBe(
      true,
    );
    expect(
      isStaleSavedChoice(
        apiError("VALIDATION_FAILED", "Validation failed", [
          { field: "equipment.lensIndex", message: "This kit has no lens at that position." },
        ]),
      ),
    ).toBe(true);
  });

  it("leaves other failures alone", () => {
    expect(isStaleSavedChoice(apiError("RESOURCE_NOT_FOUND", "Scene analysis not found."))).toBe(
      false,
    );
    expect(
      isStaleSavedChoice(
        apiError("VALIDATION_FAILED", "Validation failed", [
          { field: "focalLengthMm", message: "Out of range" },
        ]),
      ),
    ).toBe(false);
    expect(isStaleSavedChoice(new Error("network"))).toBe(false);
  });
});

describe("kit drafts", () => {
  it("lists what is missing, in order", () => {
    expect(draftProblems({ nickname: "", camera: null, lenses: [] }).map((p) => p.field)).toEqual([
      "camera",
      "nickname",
    ]);
    const noLens: KitDraft = {
      nickname: "Kit",
      camera: { kind: "catalogue", id: "b" },
      lenses: [],
    };
    expect(draftProblems(noLens)).toEqual([{ field: "lenses", message: "Add at least one lens." }]);
    expect(
      draftProblems({
        ...noLens,
        nickname: "x".repeat(41),
        lenses: [{ kind: "catalogue", id: "l" }],
      })[0].field,
    ).toBe("nickname");
  });

  it("builds the request: catalogue parts by id, a described camera with its lens", () => {
    const draft: KitDraft = {
      nickname: "  Travel kit ",
      camera: { kind: "catalogue", id: "mock-body" },
      lenses: [
        { kind: "catalogue", id: "mock-zoom" },
        { kind: "own", lens: custom.equipment.lens },
      ],
    };
    expect(toKitRequest(draft)).toEqual({
      nickname: "Travel kit",
      camera: { catalogueId: "mock-body" },
      lenses: [{ catalogueId: "mock-zoom" }, { userEntered: custom.equipment.lens }],
    });
    const own: KitDraft = {
      nickname: "Own",
      camera: { kind: "own", equipment: custom.equipment },
      lenses: [],
    };
    expect(draftProblems(own)).toEqual([]);
    expect(toKitRequest(own)).toEqual({
      nickname: "Own",
      camera: { userEntered: custom.equipment.camera },
      lenses: [{ userEntered: custom.equipment.lens }],
    });
  });

  it("turns a saved kit back into a draft that saves unchanged", () => {
    const draft = kitToDraft(kit);
    expect(toKitRequest(draft)).toEqual({
      nickname: "Travel kit",
      camera: { catalogueId: "mock-body" },
      lenses: [{ catalogueId: "mock-zoom" }, { userEntered: kit.lenses[1].userEntered }],
    });
  });

  it("puts each save error where it belongs", () => {
    expect(saveErrorTarget(apiError("CONFLICT", 'You already have equipment called "Kit".'))).toBe(
      "nickname",
    );
    expect(saveErrorTarget(apiError("CONFLICT", "You can save up to 10 kits."))).toBe("form");
    expect(
      saveErrorTarget(
        apiError("VALIDATION_FAILED", "x", [{ field: "lenses[1]", message: "No fit" }]),
      ),
    ).toBe("lenses");
    expect(
      saveErrorTarget(apiError("VALIDATION_FAILED", "x", [{ field: "camera", message: "?" }])),
    ).toBe("camera");
    expect(saveErrorTarget(apiError("RATE_LIMITED", "Too many"))).toBe("form");
  });
});

describe("moving browser gear (S9)", () => {
  it("is offered only for own gear, with kits loaded and none saved, unless declined", () => {
    expect(shouldOfferMove({ stored: custom, kits: [], declined: false })).toBe(true);
    expect(shouldOfferMove({ stored: custom, kits: undefined, declined: false })).toBe(false);
    expect(shouldOfferMove({ stored: custom, kits: [kit], declined: false })).toBe(false);
    expect(shouldOfferMove({ stored: custom, kits: [], declined: true })).toBe(false);
    expect(
      shouldOfferMove({ stored: { kind: "generic", profileId: "p" }, kits: [], declined: false }),
    ).toBe(false);
  });

  it("saves the gear as the default kit", () => {
    expect(movedKitRequest(custom)).toEqual({
      nickname: "My camera",
      camera: { userEntered: custom.equipment.camera },
      lenses: [{ userEntered: custom.equipment.lens }],
      isDefault: true,
    });
  });
});
