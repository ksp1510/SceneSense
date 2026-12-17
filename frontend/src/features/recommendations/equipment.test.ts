import { afterEach, describe, expect, it } from "vitest";
import { testGenericProfiles } from "@/test/fixtures";
import {
  STORAGE_KEY,
  customEquipmentFormSchema,
  customEquipmentToForm,
  focalRange,
  formToCustomEquipment,
  genericProfileToForm,
  parseEquipmentChoice,
  saveEquipmentChoice,
  toEquipmentRequest,
  type CustomEquipmentForm,
} from "./equipment";

const kit = testGenericProfiles[0];

function validForm(): CustomEquipmentForm {
  return { ...genericProfileToForm(kit), cameraName: "My body" };
}

afterEach(() => window.localStorage.clear());

describe("the user's own equipment form", () => {
  it("starts from a generic profile's values, with the names left blank", () => {
    const form = genericProfileToForm(kit);
    expect(form).toMatchObject({
      cameraName: "",
      sensorFormat: "APS_C",
      isoMinimum: "200",
      fastestShutterSeconds: "0.00025",
      focalLengthMinimumMm: "18",
      maximumApertureTele: "5.6",
      faceEyeDetection: false,
      bodyStabilisation: "UNKNOWN",
    });
    expect(customEquipmentFormSchema.safeParse(form).success).toBe(true);
  });

  it("rejects inconsistent values with a message on the field", () => {
    const result = customEquipmentFormSchema.safeParse({
      ...validForm(),
      isoMinimum: "800",
      isoMaximum: "400",
      focalLengthMinimumMm: "55",
      focalLengthMaximumMm: "18",
      minimumAperture: "4",
      bodyStabilisation: "NO",
      bodyStabilisationStops: "3",
    });
    expect(result.success).toBe(false);
    const fields = result.error?.issues.map((i) => i.path.join("."));
    expect(fields).toEqual(
      expect.arrayContaining([
        "isoMaximum",
        "focalLengthMaximumMm",
        "minimumAperture",
        "bodyStabilisationStops",
      ]),
    );
  });

  it("rejects text that isn't a number", () => {
    const result = customEquipmentFormSchema.safeParse({
      ...validForm(),
      focalLengthMinimumMm: "wide",
    });
    expect(result.error?.issues[0]?.message).toBe("Shortest focal length must be a number.");
  });

  it("converts to the API's shape and back", () => {
    const equipment = formToCustomEquipment({
      ...validForm(),
      bodyStabilisation: "YES",
      bodyStabilisationStops: "5",
      spotMetering: true,
    });
    expect(equipment.camera).toMatchObject({
      name: "My body",
      isoMinimum: 200,
      fastestShutterSeconds: 0.00025,
      stabilisation: { presence: "YES", ratedStops: 5 },
      spotMetering: true,
    });
    expect(equipment.lens).toMatchObject({ name: null, focalLengthMaximumMm: 55 });
    expect(formToCustomEquipment(customEquipmentToForm(equipment))).toEqual(equipment);
  });
});

describe("the equipment choice", () => {
  it("sends a generic profile by id and the user's gear as values", () => {
    expect(toEquipmentRequest({ kind: "generic", profileId: "aps-c-kit-zoom" })).toEqual({
      genericProfileId: "aps-c-kit-zoom",
    });
    const equipment = formToCustomEquipment(validForm());
    expect(toEquipmentRequest({ kind: "custom", equipment })).toBe(equipment);
  });

  it("knows the focal range of the chosen lens", () => {
    expect(
      focalRange({ kind: "generic", profileId: "aps-c-kit-zoom" }, testGenericProfiles),
    ).toEqual({ minimum: 18, maximum: 55 });
    expect(focalRange({ kind: "generic", profileId: "unknown" }, testGenericProfiles)).toBeNull();
  });

  it("is stored in this browser, and an unreadable stored value counts as none", () => {
    saveEquipmentChoice({ kind: "generic", profileId: "aps-c-kit-zoom" });
    expect(parseEquipmentChoice(window.localStorage.getItem(STORAGE_KEY))).toEqual({
      kind: "generic",
      profileId: "aps-c-kit-zoom",
    });
    expect(parseEquipmentChoice("not json")).toBeNull();
    expect(parseEquipmentChoice('{"kind":"custom","equipment":{}}')).toBeNull();
    expect(parseEquipmentChoice(null)).toBeNull();
  });
});
