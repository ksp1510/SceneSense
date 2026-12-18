import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { http, HttpResponse } from "msw";
import { afterEach, beforeEach, describe, expect, it } from "vitest";
import { problem, testGenericProfiles, testIntents, testRecommendation } from "@/test/fixtures";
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

describe("RecommendationPanel", () => {
  it("asks for the equipment first, then gets settings for the default intent", async () => {
    const user = userEvent.setup();
    renderPanel();

    const button = screen.getByRole("button", { name: "Get camera settings" });
    expect(button).toBeDisabled();
    expect(screen.getByRole("link", { name: "Or enter your own camera and lens" })).toHaveAttribute(
      "href",
      "/profile#equipment",
    );

    await screen.findByRole("option", { name: "APS-C camera, kit zoom" });
    await user.selectOptions(screen.getByLabelText("Your equipment"), "aps-c-kit-zoom");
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
