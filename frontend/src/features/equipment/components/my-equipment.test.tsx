import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { http, HttpResponse } from "msw";
import { afterEach, beforeEach, describe, expect, it } from "vitest";
import { problem, testKit } from "@/test/fixtures";
import { server } from "@/test/msw-server";
import { renderWithClient } from "@/test/render";
import { saveEquipmentChoice, STORAGE_KEY } from "@/features/recommendations/equipment";
import { MOVE_DECLINED_KEY } from "../move";
import { MoveBrowserGear } from "./move-browser-gear";
import { MyEquipment } from "./my-equipment";

let kits: unknown[];
let calls: string[];

beforeEach(() => {
  calls = [];
  kits = [testKit, { ...testKit, id: "kit-2", nickname: "Second", isDefault: false }];
  server.use(
    http.get("*/api/v1/equipment", () => HttpResponse.json(kits)),
    http.delete("*/api/v1/equipment/:id", ({ params }) => {
      calls.push(`DELETE ${params.id}`);
      kits = kits.filter((k) => (k as { id: string }).id !== params.id);
      return new HttpResponse(null, { status: 204 });
    }),
    http.put("*/api/v1/equipment/:id/default", ({ params }) => {
      calls.push(`DEFAULT ${params.id}`);
      return HttpResponse.json({ ...testKit, id: String(params.id), isDefault: true });
    }),
  );
});

afterEach(() => window.localStorage.clear());

describe("MyEquipment", () => {
  it("lists kits with each part's source", async () => {
    renderWithClient(<MyEquipment />);
    const kit = await screen.findByRole("article", { name: "Travel kit" });
    expect(within(kit).getByText("Default")).toBeInTheDocument();
    expect(within(kit).getByText(/Mockmaker M1/)).toHaveTextContent("Verified specification");
    expect(within(kit).getByText(/Mockmaker 24-105mm/)).toHaveTextContent(
      "Unverified specification",
    );
    expect(within(kit).getByText(/Old 50/)).toHaveTextContent("Your own values");
    expect(within(kit).getByRole("link", { name: "Edit" })).toHaveAttribute(
      "href",
      "/equipment/edit?id=kit-1",
    );
  });

  it("deletes only after a confirmation that names the kit", async () => {
    const user = userEvent.setup();
    renderWithClient(<MyEquipment />);
    const second = await screen.findByRole("article", { name: "Second" });
    await user.click(within(second).getByRole("button", { name: "Delete" }));
    expect(within(second).getByText(/Delete “Second”\? This can't be undone./)).toBeInTheDocument();
    await user.click(within(second).getByRole("button", { name: "Keep it" }));
    expect(calls).toEqual([]);

    await user.click(within(second).getByRole("button", { name: "Delete" }));
    await user.click(within(second).getByRole("button", { name: "Delete permanently" }));
    await waitFor(() => expect(screen.queryByRole("article", { name: "Second" })).toBeNull());
    expect(calls).toEqual(["DELETE kit-2"]);
  });

  it("makes another kit the default", async () => {
    const user = userEvent.setup();
    renderWithClient(<MyEquipment />);
    const second = await screen.findByRole("article", { name: "Second" });
    await user.click(within(second).getByRole("button", { name: "Make default" }));
    await waitFor(() => expect(calls).toEqual(["DEFAULT kit-2"]));
  });

  it("marks a part that isn't available here", async () => {
    kits = [
      {
        ...testKit,
        lenses: [{ ...testKit.lenses[0], available: false, name: null, source: null }],
      },
    ];
    renderWithClient(<MyEquipment />);
    const kit = await screen.findByRole("article", { name: "Travel kit" });
    expect(within(kit).getByText("Not available here")).toBeInTheDocument();
    expect(within(kit).getByText(/can't be used for settings/)).toBeInTheDocument();
  });

  it("says when nothing is saved, and when the list can't load", async () => {
    kits = [];
    const { unmount } = renderWithClient(<MyEquipment />);
    expect(await screen.findByText(/No equipment saved yet/)).toBeInTheDocument();
    unmount();
    server.use(http.get("*/api/v1/equipment", () => problem(503, "SERVICE_UNAVAILABLE", "Down.")));
    renderWithClient(<MyEquipment />);
    expect(await screen.findByRole("alert")).toHaveTextContent("couldn't be loaded");
  });
});

describe("MoveBrowserGear", () => {
  const custom = {
    kind: "custom" as const,
    equipment: {
      camera: {
        name: "My body",
        sensorFormat: "APS_C" as const,
        isoMinimum: 100,
        isoMaximum: 25600,
        slowestShutterSeconds: 30,
        fastestShutterSeconds: 1 / 4000,
        stabilisation: { presence: "UNKNOWN" as const, ratedStops: null },
        faceEyeDetection: false,
        animalDetection: false,
        tracking: false,
        spotMetering: false,
        bracketing: false,
      },
      lens: {
        name: "Kit zoom",
        focalLengthMinimumMm: 18,
        focalLengthMaximumMm: 55,
        maximumApertureWide: 3.5,
        maximumApertureTele: 5.6,
        minimumAperture: 22,
        stabilisation: { presence: "UNKNOWN" as const, ratedStops: null },
      },
    },
  };

  it("saves the browser's gear to the account and uses the saved kit instead", async () => {
    const user = userEvent.setup();
    kits = [];
    let posted: unknown;
    server.use(
      http.post("*/api/v1/equipment", async ({ request }) => {
        posted = await request.json();
        return HttpResponse.json({ ...testKit, id: "moved" }, { status: 201 });
      }),
    );
    saveEquipmentChoice(custom);
    renderWithClient(<MoveBrowserGear />);
    expect(
      await screen.findByText(/This device has your My body with Kit zoom/),
    ).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Save to my account" }));
    await waitFor(() =>
      expect(JSON.parse(window.localStorage.getItem(STORAGE_KEY) ?? "null")).toEqual({
        kind: "saved",
        equipmentId: "moved",
        lensIndex: 0,
      }),
    );
    expect(posted).toMatchObject({ nickname: "My camera", isDefault: true });
  });

  it("isn't shown again after Not now, and the browser gear keeps working", async () => {
    const user = userEvent.setup();
    kits = [];
    saveEquipmentChoice(custom);
    const { unmount } = renderWithClient(<MoveBrowserGear />);
    await user.click(await screen.findByRole("button", { name: "Not now" }));
    expect(screen.queryByText(/This device has your/)).toBeNull();
    expect(window.localStorage.getItem(MOVE_DECLINED_KEY)).toBe("true");
    expect(JSON.parse(window.localStorage.getItem(STORAGE_KEY) ?? "null").kind).toBe("custom");
    unmount();
    renderWithClient(<MoveBrowserGear />);
    await waitFor(() => expect(screen.queryByText(/This device has your/)).toBeNull());
  });

  it("isn't offered when the account already has kits", async () => {
    saveEquipmentChoice(custom);
    renderWithClient(<MoveBrowserGear />);
    await screen.findByText((_, el) => el?.tagName === "BODY");
    await waitFor(() => expect(screen.queryByText(/This device has your/)).toBeNull());
  });
});
