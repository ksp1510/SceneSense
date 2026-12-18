import { screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { http, HttpResponse } from "msw";
import { beforeEach, describe, expect, it } from "vitest";
import { problem, testIntents, testRecommendation, testSavedRecommendation } from "@/test/fixtures";
import { server } from "@/test/msw-server";
import { renderWithClient } from "@/test/render";
import { CompareScreen } from "./compare-screen";

const first = testSavedRecommendation;
const second = {
  ...testSavedRecommendation,
  id: "saved-2",
  intent: "BOKEH",
  createdAt: "2026-12-17T12:10:00Z",
  recommendation: {
    ...testRecommendation,
    intent: "BOKEH",
    settings: testRecommendation.settings.map((s) =>
      s.setting === "APERTURE" ? { ...s, value: "2.8", display: "f/2.8" } : s,
    ),
  },
};

let saved: Record<string, unknown>;

beforeEach(() => {
  saved = { "saved-1": first, "saved-2": second };
  server.use(
    http.get("*/api/v1/intents", () => HttpResponse.json(testIntents)),
    http.get("*/api/v1/saved-recommendations/:id", ({ params }) => {
      const found = saved[params.id as string];
      return found
        ? HttpResponse.json(found)
        : problem(404, "RESOURCE_NOT_FOUND", "Saved recommendation not found.");
    }),
  );
});

describe("CompareScreen", () => {
  it("shows the two side by side and marks what differs", async () => {
    renderWithClient(<CompareScreen a="saved-1" b="saved-2" />);
    expect(
      await screen.findByRole("heading", { name: "Compare saved settings" }),
    ).toBeInTheDocument();
    expect(screen.getByRole("status")).toHaveTextContent("1 difference.");
    expect(await screen.findByRole("link", { name: "Balanced" })).toHaveAttribute(
      "href",
      "/history/saved?id=saved-1",
    );

    const aperture = screen.getByRole("row", { name: /Aperture/ });
    expect(aperture).toHaveAttribute("data-differs", "true");
    expect(within(aperture).getByText("Differs")).toBeInTheDocument();
    expect(within(aperture).getByText("f/2.8")).toBeInTheDocument();
    const iso = screen.getByRole("row", { name: /^ISO/ });
    expect(iso).not.toHaveAttribute("data-differs");
    expect(within(iso).queryByText("Differs")).not.toBeInTheDocument();
  });

  it("can show only the differences", async () => {
    const user = userEvent.setup();
    renderWithClient(<CompareScreen a="saved-1" b="saved-2" />);
    await screen.findByRole("row", { name: /Aperture/ });
    await user.click(screen.getByRole("checkbox", { name: "Show only differences" }));
    // The header row plus the one difference.
    expect(screen.getAllByRole("row")).toHaveLength(2);
    expect(screen.queryByRole("row", { name: /^ISO/ })).not.toBeInTheDocument();
  });

  it("notes different engine versions", async () => {
    saved = { ...saved, "saved-2": { ...second, engineVersion: "photography-engine.v0" } };
    renderWithClient(<CompareScreen a="saved-1" b="saved-2" />);
    expect(
      await screen.findByText(/different versions of the settings engine/),
    ).toBeInTheDocument();
  });

  it("refuses settings from different scenes", async () => {
    saved = { ...saved, "saved-2": { ...second, sceneAnalysisId: "analysis-2" } };
    renderWithClient(<CompareScreen a="saved-1" b="saved-2" />);
    expect(await screen.findByRole("alert")).toHaveTextContent(/different scenes/);
    expect(screen.queryByRole("table")).not.toBeInTheDocument();
  });

  it("says when one of them isn't in the user's history", async () => {
    renderWithClient(<CompareScreen a="saved-1" b="gone" />);
    expect(await screen.findByRole("alert")).toHaveTextContent(/isn't in your history/);
  });
});
