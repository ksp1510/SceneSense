import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { http, HttpResponse } from "msw";
import { afterEach, beforeEach, describe, expect, it } from "vitest";
import {
  problem,
  testGenericProfiles,
  testIntents,
  testKit,
  testRecommendation,
  testSavedRecommendation,
} from "@/test/fixtures";
import { server } from "@/test/msw-server";
import { renderWithClient } from "@/test/render";
import { saveEquipmentChoice } from "../equipment";
import { RecommendationPanel } from "./recommendation-panel";

let requests: Record<string, unknown>[];

beforeEach(() => {
  requests = [];
  server.use(
    http.get("*/api/v1/intents", () => HttpResponse.json(testIntents)),
    http.get("*/api/v1/equipment/generic-profiles", () => HttpResponse.json(testGenericProfiles)),
    http.get("*/api/v1/equipment", () => HttpResponse.json([])),
    http.post("*/api/v1/recommendations", async ({ request }) => {
      const body = (await request.json()) as Record<string, unknown>;
      requests.push(body);
      return HttpResponse.json(
        body.meterReading
          ? {
              ...testRecommendation,
              meteredExposure: { aperture: "f/8", shutter: "1/250 s", iso: "ISO 100", ev100: 14 },
            }
          : testRecommendation,
      );
    }),
  );
});

afterEach(() => window.localStorage.clear());

function renderPanel() {
  return renderWithClient(<RecommendationPanel sceneAnalysisId="analysis-1" />);
}

describe("RecommendationPanel with saved equipment", () => {
  it("uses the default kit when nothing is chosen, with its lens's focal range", async () => {
    const user = userEvent.setup();
    server.use(http.get("*/api/v1/equipment", () => HttpResponse.json([testKit])));
    renderPanel();

    const picker = await screen.findByLabelText("Your equipment");
    await waitFor(() => expect(picker).toHaveValue("saved:kit-1:0"));
    expect(picker).toHaveAccessibleDescription(
      "Camera: Verified specification. Lens: Unverified specification.",
    );
    const focal = screen.getByLabelText("Focal length (mm, optional)");
    expect(focal).toHaveAccessibleDescription(expect.stringContaining("24–105 mm"));
    await user.type(focal, "35");
    await user.click(screen.getByRole("button", { name: "Get camera settings" }));
    await waitFor(() =>
      expect(requests[0]).toMatchObject({
        equipment: { savedEquipmentId: "kit-1", lensIndex: 0 },
        focalLengthMm: 35,
      }),
    );

    // Another lens of the kit: a prime, so no focal-length field.
    await user.selectOptions(picker, "saved:kit-1:1");
    expect(screen.queryByLabelText("Focal length (mm, optional)")).toBeNull();
    await user.click(screen.getByRole("button", { name: "Get camera settings" }));
    await waitFor(() =>
      expect(requests[1]?.equipment).toEqual({ savedEquipmentId: "kit-1", lensIndex: 1 }),
    );
  });

  it("shows the camera maker's own name for a setting, with its source", async () => {
    const user = userEvent.setup();
    server.use(
      http.get("*/api/v1/equipment", () => HttpResponse.json([testKit])),
      http.post("*/api/v1/recommendations", () =>
        HttpResponse.json({
          ...testRecommendation,
          settings: [
            {
              ...testRecommendation.settings[0],
              setting: "SHOOTING_MODE",
              value: "APERTURE_PRIORITY",
              display: "Aperture priority",
              manufacturerTerm: {
                name: "Av",
                sourceUrl: "https://example.com/manual",
                sourceTitle: "Example manual (mock data)",
                verification: "UNVERIFIED",
              },
            },
            ...testRecommendation.settings.slice(1),
          ],
        }),
      ),
    );
    renderPanel();
    await waitFor(() =>
      expect(screen.getByLabelText("Your equipment")).toHaveValue("saved:kit-1:0"),
    );
    await user.click(screen.getByRole("button", { name: "Get camera settings" }));

    const mode = await screen.findByRole("article", { name: "Shooting mode" });
    expect(within(mode).getByText("Aperture priority")).toBeInTheDocument();
    expect(within(mode).getByText(/On your camera:/)).toHaveTextContent("On your camera: Av");
    expect(
      within(mode).getByRole("link", {
        name: "Source: Example manual (mock data) (opens in a new tab)",
      }),
    ).toHaveAttribute("href", "https://example.com/manual");
    expect(within(mode).getByText("Unverified name")).toBeInTheDocument();
    // Settings without a name show none.
    expect(
      within(screen.getByRole("article", { name: "Shutter speed" })).queryByText(/On your camera:/),
    ).toBeNull();
  });

  it("offers only usable lenses", async () => {
    const broken = {
      ...testKit,
      lenses: [
        { ...testKit.lenses[0], available: false, name: null, source: null },
        testKit.lenses[1],
      ],
    };
    server.use(http.get("*/api/v1/equipment", () => HttpResponse.json([broken])));
    renderPanel();
    await waitFor(() =>
      expect(screen.getByLabelText("Your equipment")).toHaveValue("saved:kit-1:1"),
    );
    expect(screen.queryByRole("option", { name: /24-105/ })).toBeNull();
  });

  it("forgets a saved kit that is gone, and shows the error", async () => {
    const user = userEvent.setup();
    saveEquipmentChoice({ kind: "saved", equipmentId: "gone", lensIndex: 0 });
    server.use(
      // The kit list failed to load, so the remembered kit is tried.
      http.get("*/api/v1/equipment", () => problem(503, "SERVICE_UNAVAILABLE", "Down.")),
      http.post("*/api/v1/recommendations", () =>
        problem(404, "RESOURCE_NOT_FOUND", "Saved equipment not found."),
      ),
    );
    renderPanel();
    await user.click(await screen.findByRole("button", { name: "Get camera settings" }));
    expect(await screen.findByRole("alert")).toHaveTextContent("Saved equipment not found.");
    await waitFor(() => expect(window.localStorage.getItem("scenesense.equipment.v1")).toBeNull());
  });
});

describe("RecommendationPanel", () => {
  it("asks for the equipment first, then gets settings for the default intent", async () => {
    const user = userEvent.setup();
    renderPanel();

    const button = screen.getByRole("button", { name: "Get camera settings" });
    expect(button).toBeDisabled();
    expect(screen.getByRole("link", { name: "Manage my equipment" })).toHaveAttribute(
      "href",
      "/profile#equipment",
    );

    await screen.findByRole("option", { name: "APS-C camera, kit zoom" });
    await user.selectOptions(screen.getByLabelText("Your equipment"), "generic:aps-c-kit-zoom");
    expect(await screen.findByText("APS-C camera, kit zoom")).toBeInTheDocument();
    const intent = await screen.findByRole("combobox", { name: "Creative intent" });
    expect(intent).toHaveValue("BALANCED");
    expect(intent).toHaveAccessibleDescription(testIntents[0].description);

    await user.click(screen.getByRole("button", { name: "Get camera settings" }));

    await screen.findByRole("list", { name: "Recommended settings" });
    expect(requests[0]).toEqual({
      sceneAnalysisId: "analysis-1",
      equipment: { genericProfileId: "aps-c-kit-zoom" },
      intent: "BALANCED",
    });

    // Another intent: its description replaces Balanced's, and the request names it.
    await user.selectOptions(intent, "MAXIMUM_SHARPNESS");
    expect(intent).toHaveAccessibleDescription(testIntents[1].description);
    await user.click(screen.getByRole("button", { name: "Get camera settings" }));
    await waitFor(() => expect(requests[1]?.intent).toBe("MAXIMUM_SHARPNESS"));
  });

  it("shows each setting with its status and evidence, and no shutter number before metering", async () => {
    const user = userEvent.setup();
    saveEquipmentChoice({ kind: "generic", profileId: "aps-c-kit-zoom" });
    renderPanel();
    await user.click(await screen.findByRole("button", { name: "Get camera settings" }));

    const shutter = await screen.findByRole("article", { name: "Shutter speed" });
    expect(within(shutter).getByText("Needs your meter reading")).toBeInTheDocument();
    expect(within(shutter).getByText("Set by your camera's meter")).toBeInTheDocument();
    expect(within(shutter).queryByText(/\d/)).toBeNull();

    const aperture = screen.getByRole("article", { name: "Aperture" });
    expect(within(aperture).getByText("f/8")).toBeInTheDocument();
    expect(within(aperture).getByText("Generic profile")).toBeInTheDocument();
    expect(within(aperture).getByText("From the scene")).toBeInTheDocument();
    expect(
      within(screen.getByRole("article", { name: "ISO" })).getByText("Range"),
    ).toBeInTheDocument();

    expect(
      screen.getByRole("heading", { name: /Slowest shutter speed: 1\/80 s/ }),
    ).toBeInTheDocument();
    expect(
      within(screen.getByRole("region", { name: "Assumptions" })).getByText(/generic equipment/),
    ).toBeInTheDocument();
  });

  it("sends the meter reading for exact settings", async () => {
    const user = userEvent.setup();
    saveEquipmentChoice({ kind: "generic", profileId: "aps-c-kit-zoom" });
    renderPanel();
    await user.click(await screen.findByRole("button", { name: "Get camera settings" }));
    await screen.findByRole("list", { name: "Recommended settings" });

    await user.click(screen.getByRole("button", { name: "Calculate exact settings" }));
    expect(await screen.findByText("Choose the aperture your camera shows.")).toBeInTheDocument();

    await user.selectOptions(screen.getByRole("combobox", { name: "Aperture" }), "f/8");
    await user.selectOptions(screen.getByRole("combobox", { name: "Shutter speed" }), "1/250 s");
    await user.selectOptions(screen.getByRole("combobox", { name: "ISO" }), "ISO 100");
    await user.click(screen.getByRole("button", { name: "Calculate exact settings" }));

    expect(await screen.findByText(/Calculated from your meter reading/)).toBeInTheDocument();
    expect(requests[1]?.meterReading).toEqual({ aperture: 8, shutterSeconds: 0.004, iso: 100 });
  });

  it("checks the focal length against the lens before sending", async () => {
    const user = userEvent.setup();
    saveEquipmentChoice({ kind: "generic", profileId: "aps-c-kit-zoom" });
    renderPanel();

    const focal = await screen.findByLabelText("Focal length (mm, optional)");
    await user.type(focal, "200");
    await user.click(screen.getByRole("button", { name: "Get camera settings" }));
    expect(screen.getByText("Enter a focal length from 18 to 55 mm.")).toBeInTheDocument();
    expect(requests).toHaveLength(0);

    await user.clear(focal);
    await user.type(focal, "35");
    await user.click(screen.getByRole("button", { name: "Get camera settings" }));
    await waitFor(() => expect(requests[0]?.focalLengthMm).toBe(35));
  });

  it("offers no focal length for a prime lens", async () => {
    saveEquipmentChoice({ kind: "generic", profileId: "full-frame-50mm-prime" });
    renderPanel();
    await screen.findByText("Full-frame camera, 50 mm prime");
    expect(screen.queryByLabelText("Focal length (mm, optional)")).toBeNull();
  });

  it("shows an error from the API", async () => {
    const user = userEvent.setup();
    server.use(
      http.post("*/api/v1/recommendations", () =>
        problem(404, "RESOURCE_NOT_FOUND", "Scene analysis not found."),
      ),
    );
    saveEquipmentChoice({ kind: "generic", profileId: "aps-c-kit-zoom" });
    renderPanel();
    await user.click(await screen.findByRole("button", { name: "Get camera settings" }));
    expect(await screen.findByRole("alert")).toBeInTheDocument();
    expect(screen.queryByRole("list", { name: "Recommended settings" })).toBeNull();
  });
});

describe("RecommendationPanel: saving", () => {
  it("saves the request that produced the settings on screen and links to it", async () => {
    const user = userEvent.setup();
    const saves: Record<string, unknown>[] = [];
    server.use(
      http.post("*/api/v1/saved-recommendations", async ({ request }) => {
        saves.push((await request.json()) as Record<string, unknown>);
        return HttpResponse.json(testSavedRecommendation, { status: 201 });
      }),
    );
    saveEquipmentChoice({ kind: "generic", profileId: "aps-c-kit-zoom" });
    renderPanel();
    await user.click(await screen.findByRole("button", { name: "Get camera settings" }));
    await user.click(await screen.findByRole("button", { name: "Save these settings" }));

    expect(await screen.findByRole("link", { name: "View saved settings" })).toHaveAttribute(
      "href",
      "/history/saved?id=saved-1",
    );
    expect(saves).toEqual([requests[0]]);
  });

  it("shows the server's reason when saving is refused", async () => {
    const user = userEvent.setup();
    server.use(
      http.post("*/api/v1/saved-recommendations", () =>
        problem(409, "CONFLICT", "This scene already has 50 saved recommendations."),
      ),
    );
    saveEquipmentChoice({ kind: "generic", profileId: "aps-c-kit-zoom" });
    renderPanel();
    await user.click(await screen.findByRole("button", { name: "Get camera settings" }));
    await user.click(await screen.findByRole("button", { name: "Save these settings" }));
    expect(await screen.findByText(/already has 50 saved/)).toBeInTheDocument();
  });
});
