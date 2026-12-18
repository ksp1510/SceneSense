import { screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { http, HttpResponse } from "msw";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { testGenericProfiles, testIntents, testSceneAnalysis } from "@/test/fixtures";
import { server } from "@/test/msw-server";
import { renderWithClient } from "@/test/render";
import type { SceneAnalysis } from "../schemas";
import { SceneResults } from "./scene-results";

function renderResults(analysis: SceneAnalysis = testSceneAnalysis) {
  const onRetake = vi.fn();
  const onDone = vi.fn();
  renderWithClient(
    <SceneResults analysis={analysis} imageUrl="blob:frame" onRetake={onRetake} onDone={onDone} />,
  );
  return { onRetake, onDone };
}

function panel(name: string) {
  return screen.getByRole("region", { name: new RegExp(`^${name}`) });
}

beforeEach(() => {
  server.use(
    http.get("*/api/v1/intents", () => HttpResponse.json(testIntents)),
    http.get("*/api/v1/equipment/generic-profiles", () => HttpResponse.json(testGenericProfiles)),
  );
});

describe("SceneResults", () => {
  it("shows the scene, subject, lighting and movement as readouts", () => {
    renderResults();

    expect(screen.getByRole("heading", { level: 1, name: "Scene analysis" })).toHaveFocus();
    expect(screen.getByText("Landscape")).toBeInTheDocument();
    expect(screen.getByText("Outdoors")).toBeInTheDocument();

    const subject = panel("Primary subject");
    expect(within(subject).getByText("Snow-capped mountain range")).toBeInTheDocument();
    expect(within(subject).getByText("Landscape feature")).toBeInTheDocument();
    expect(within(subject).getByText("Very far")).toBeInTheDocument();
    expect(within(subject).getByText(/Also in frame: Lake · Pine trees/)).toBeInTheDocument();

    const lighting = panel("Lighting");
    for (const value of ["Golden hour", "Soft", "Back", "High", "Medium"]) {
      expect(within(lighting).getByText(value)).toBeInTheDocument();
    }
    expect(within(lighting).getByText(/not a light measurement/)).toBeInTheDocument();

    expect(within(panel("Movement")).getByText("Stationary")).toBeInTheDocument();
    const challenges = screen.getByRole("list", { name: "Photographic challenges" });
    expect(
      within(challenges)
        .getAllByRole("listitem")
        .map((li) => li.textContent),
    ).toEqual(["High dynamic range", "Backlight"]);
  });

  it("labels each confidence, and shows low confidence as uncertain", () => {
    renderResults();
    expect(within(panel("Primary subject")).getByText("Confident")).toBeInTheDocument();
    expect(within(panel("Lighting")).getByText("Likely")).toBeInTheDocument();
    const movement = within(panel("Movement")).getByText("Uncertain");
    expect(movement).toHaveAttribute("data-confidence", "LOW");
  });

  it("keeps what was seen, assumed and unknown apart", () => {
    renderResults();
    expect(
      within(screen.getByRole("region", { name: "What the AI saw" })).getByText(
        "Bright sky above shaded foreground trees",
      ),
    ).toBeInTheDocument();
    expect(
      within(screen.getByRole("region", { name: "What it assumed" })).getByText(
        "The sun is setting rather than rising",
      ),
    ).toBeInTheDocument();
    expect(
      within(screen.getByRole("region", { name: "What it couldn't tell" })).getByText(
        /can't be measured/,
      ),
    ).toBeInTheDocument();
    expect(
      within(screen.getByRole("region", { name: "Composition" })).getByText(/lower third/),
    ).toBeInTheDocument();
  });

  it("offers camera settings for this analysis, with no values until asked", async () => {
    renderResults();
    expect(screen.getByRole("heading", { level: 2, name: "Camera settings" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Get camera settings" })).toBeInTheDocument();
    expect(await screen.findByRole("combobox", { name: "Creative intent" })).toHaveValue(
      "BALANCED",
    );
    expect(screen.queryByText(/Not available yet/)).toBeNull();
    expect(screen.queryByText(/f\/\d/)).toBeNull();
    expect(screen.queryByText(/ISO \d/)).toBeNull();
  });

  it("warns first when the frame was unusable", () => {
    renderResults({
      ...testSceneAnalysis,
      facts: {
        ...testSceneAnalysis.facts,
        imageQuality: { usable: false, issues: ["TOO_DARK", "MOTION_BLUR"] },
      },
    });
    const alert = screen.getByRole("alert");
    expect(alert).toHaveTextContent("This frame is hard to analyse");
    expect(alert).toHaveTextContent("Too dark, Motion blur.");
  });

  it("shows the photographer's description when there was one", () => {
    renderResults({ ...testSceneAnalysis, additionalContext: "Kids playing football" });
    expect(screen.getByText("Your description: “Kids playing football”")).toBeInTheDocument();
  });

  it("offers a new frame or finishing", async () => {
    const user = userEvent.setup();
    const { onRetake, onDone } = renderResults();
    await user.click(screen.getByRole("button", { name: "New frame" }));
    await user.click(screen.getByRole("button", { name: "Done" }));
    expect(onRetake).toHaveBeenCalledOnce();
    expect(onDone).toHaveBeenCalledOnce();
  });
});
