import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { http, HttpResponse } from "msw";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { problem, testGenericProfiles, testIntents, testSceneAnalysis } from "@/test/fixtures";
import { server } from "@/test/msw-server";
import { navigation, nextNavigationMock } from "@/test/next-navigation";
import { renderWithClient } from "@/test/render";
import { AnalysisScreen } from "./analysis-screen";

vi.mock("next/navigation", () => nextNavigationMock());

const saved = {
  id: "saved-1",
  createdAt: "2026-12-17T12:05:00Z",
  intent: "BALANCED",
  equipmentLabel: "Generic APS-C body with Generic 18–55 mm kit zoom",
  engineVersion: "photography-engine.v1",
  favourite: true,
  hasFeedback: true,
};

let analysis: Record<string, unknown>;
let notes: unknown[];

beforeEach(() => {
  navigation.reset();
  notes = [];
  analysis = { ...testSceneAnalysis, note: "First try", savedRecommendations: [saved] };
  vi.spyOn(URL, "createObjectURL").mockReturnValue("blob:thumb");
  vi.spyOn(URL, "revokeObjectURL").mockReturnValue(undefined);
  server.use(
    http.get("*/api/v1/intents", () => HttpResponse.json(testIntents)),
    http.get("*/api/v1/equipment/generic-profiles", () => HttpResponse.json(testGenericProfiles)),
    http.get("*/api/v1/equipment", () => HttpResponse.json([])),
    http.get("*/api/v1/scene-analyses/analysis-1", () => HttpResponse.json(analysis)),
    http.get("*/api/v1/scene-analyses/analysis-1/thumbnail", () =>
      HttpResponse.arrayBuffer(new Uint8Array([0xff, 0xd8, 0xff]).buffer, {
        headers: { "Content-Type": "image/jpeg" },
      }),
    ),
    http.put("*/api/v1/scene-analyses/analysis-1/note", async ({ request }) => {
      const body = (await request.json()) as { note: string };
      notes.push(body.note);
      analysis = { ...analysis, note: body.note || null };
      return HttpResponse.json(analysis);
    }),
  );
});

describe("AnalysisScreen", () => {
  it("shows the facts, the note and the saved settings with links", async () => {
    renderWithClient(<AnalysisScreen id="analysis-1" />);
    expect(await screen.findByRole("heading", { name: "Scene analysis" })).toBeInTheDocument();
    expect(screen.getByText("Snow-capped mountain range")).toBeInTheDocument();
    expect(screen.getByLabelText("Note")).toHaveValue("First try");
    const link = await screen.findByRole("link", { name: /Balanced/ });
    expect(link).toHaveAttribute("href", "/history/saved?id=saved-1");
    expect(within(link).getByLabelText("Starred")).toBeInTheDocument();
    expect(within(link).getByLabelText("Has feedback")).toBeInTheDocument();
    // Settings can be calculated again from here.
    expect(screen.getByRole("button", { name: "Get camera settings" })).toBeInTheDocument();
  });

  it("saves and clears the note, with the length checked first", async () => {
    const user = userEvent.setup();
    renderWithClient(<AnalysisScreen id="analysis-1" />);
    const note = await screen.findByLabelText("Note");

    await user.clear(note);
    await user.click(note);
    await user.paste("x".repeat(1001));
    await user.click(screen.getByRole("button", { name: "Save note" }));
    expect(await screen.findByText(/Keep the note under 1000/)).toBeInTheDocument();
    expect(notes).toHaveLength(0);

    await user.clear(note);
    await user.type(note, "  Use a tripod  ");
    await user.click(screen.getByRole("button", { name: "Save note" }));
    await waitFor(() => expect(notes).toEqual(["Use a tripod"]));
    expect(await screen.findByText("Saved.")).toBeInTheDocument();
  });

  it("shows the kept thumbnail and deletes it", async () => {
    const user = userEvent.setup();
    analysis = { ...analysis, hasThumbnail: true };
    let removed = false;
    server.use(
      http.delete("*/api/v1/scene-analyses/analysis-1/thumbnail", () => {
        removed = true;
        analysis = { ...analysis, hasThumbnail: false };
        return new HttpResponse(null, { status: 204 });
      }),
    );
    renderWithClient(<AnalysisScreen id="analysis-1" />);
    expect(await screen.findByAltText("Thumbnail of the analysed frame")).toHaveAttribute(
      "src",
      "blob:thumb",
    );
    await user.click(screen.getByRole("button", { name: "Delete thumbnail" }));
    await user.click(
      within(screen.getByRole("group", { name: "Confirm deletion" })).getByRole("button", {
        name: "Delete thumbnail",
      }),
    );
    await waitFor(() =>
      expect(screen.queryByAltText("Thumbnail of the analysed frame")).not.toBeInTheDocument(),
    );
    expect(removed).toBe(true);
  });

  it("deletes the analysis after naming what goes, then returns to History", async () => {
    const user = userEvent.setup();
    server.use(
      http.delete(
        "*/api/v1/scene-analyses/analysis-1",
        () => new HttpResponse(null, { status: 204 }),
      ),
    );
    renderWithClient(<AnalysisScreen id="analysis-1" />);
    await user.click(await screen.findByRole("button", { name: "Delete analysis" }));
    expect(screen.getByText(/and its 1 saved setting, with its note/)).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Delete permanently" }));
    await waitFor(() => expect(navigation.router.replace).toHaveBeenCalledWith("/history"));
  });

  it("says when the analysis isn't in the user's history", async () => {
    server.use(
      http.get("*/api/v1/scene-analyses/gone", () =>
        problem(404, "RESOURCE_NOT_FOUND", "Scene analysis not found."),
      ),
    );
    renderWithClient(<AnalysisScreen id="gone" />);
    expect(await screen.findByRole("alert")).toHaveTextContent(/isn't in your history/);
    expect(screen.getByRole("link", { name: "Back to History" })).toHaveAttribute(
      "href",
      "/history",
    );
  });

  it("treats a link without an id as not found", () => {
    renderWithClient(<AnalysisScreen id="" />);
    expect(screen.getByRole("alert")).toHaveTextContent(/isn't in your history/);
  });

  it("offers to compare two saved settings once there are two", async () => {
    const user = userEvent.setup();
    const newer = { ...saved, id: "saved-2", intent: "BOKEH", createdAt: "2026-12-17T12:10:00Z" };
    analysis = { ...analysis, savedRecommendations: [newer, saved] };
    renderWithClient(<AnalysisScreen id="analysis-1" />);
    const compare = await screen.findByRole("link", { name: "Compare" });
    expect(compare).toHaveAttribute("href", "/history/compare?a=saved-1&b=saved-2");

    await user.selectOptions(screen.getByLabelText("With B"), "saved-1");
    expect(screen.getByText("Choose two different saved settings.")).toBeInTheDocument();
    expect(screen.queryByRole("link", { name: "Compare" })).not.toBeInTheDocument();
  });

  it("doesn't offer comparison with a single saved setting", async () => {
    renderWithClient(<AnalysisScreen id="analysis-1" />);
    await screen.findByRole("link", { name: /Balanced/ });
    expect(screen.queryByRole("link", { name: "Compare" })).not.toBeInTheDocument();
  });
});
