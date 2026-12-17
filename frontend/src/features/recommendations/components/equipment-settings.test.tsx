import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { http, HttpResponse } from "msw";
import { afterEach, beforeEach, describe, expect, it } from "vitest";
import { testGenericProfiles } from "@/test/fixtures";
import { server } from "@/test/msw-server";
import { renderWithClient } from "@/test/render";
import { STORAGE_KEY, saveEquipmentChoice } from "../equipment";
import { EquipmentSettings } from "./equipment-settings";

beforeEach(() => {
  server.use(
    http.get("*/api/v1/equipment/generic-profiles", () => HttpResponse.json(testGenericProfiles)),
  );
});

afterEach(() => window.localStorage.clear());

const stored = () => JSON.parse(window.localStorage.getItem(STORAGE_KEY) ?? "null");

describe("EquipmentSettings", () => {
  it("saves a generic profile in this browser", async () => {
    const user = userEvent.setup();
    renderWithClient(<EquipmentSettings />);

    const select = await screen.findByLabelText("Closest type");
    await user.selectOptions(select, "full-frame-50mm-prime");
    expect(screen.getByText(/50 mm f\/1.8 class prime/)).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Save" }));

    expect(stored()).toEqual({ kind: "generic", profileId: "full-frame-50mm-prime" });
    expect(screen.getByRole("status")).toHaveTextContent("Saved");
  });

  it("starts the user's own gear from the chosen generic profile, and validates it", async () => {
    const user = userEvent.setup();
    saveEquipmentChoice({ kind: "generic", profileId: "aps-c-kit-zoom" });
    renderWithClient(<EquipmentSettings />);

    await user.click(await screen.findByRole("radio", { name: /My own camera and lens/ }));
    expect(screen.getByLabelText("Shortest focal length (mm)")).toHaveValue("18");
    expect(screen.getByLabelText("Sensor format")).toHaveValue("APS_C");

    await user.type(
      screen.getByLabelText("Name (optional)", { selector: "#camera-name" }),
      "My body",
    );
    await user.selectOptions(screen.getByLabelText("Highest native ISO"), "ISO 25600");
    await user.click(screen.getByLabelText("Face or eye detection autofocus"));
    const narrowest = screen.getByLabelText("Narrowest aperture (f/)");
    await user.clear(narrowest);
    await user.type(narrowest, "4");
    await user.click(screen.getByRole("button", { name: "Save my equipment" }));

    expect(
      await screen.findByText("The narrowest aperture must be narrower than the widest."),
    ).toBeInTheDocument();
    expect(stored()).toEqual({ kind: "generic", profileId: "aps-c-kit-zoom" });

    await user.clear(narrowest);
    await user.type(narrowest, "22");
    await user.click(screen.getByRole("button", { name: "Save my equipment" }));

    const saved = stored();
    expect(saved.kind).toBe("custom");
    expect(saved.equipment.camera).toMatchObject({
      name: "My body",
      isoMaximum: 25600,
      faceEyeDetection: true,
    });
    expect(saved.equipment.lens).toMatchObject({ focalLengthMinimumMm: 18, minimumAperture: 22 });
  });
});
