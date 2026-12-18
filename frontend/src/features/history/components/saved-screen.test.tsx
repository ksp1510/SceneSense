import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { http, HttpResponse } from "msw";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { testIntents, testSavedRecommendation } from "@/test/fixtures";
import { server } from "@/test/msw-server";
import { navigation, nextNavigationMock } from "@/test/next-navigation";
import { renderWithClient } from "@/test/render";
import { SavedScreen } from "./saved-screen";

vi.mock("next/navigation", () => nextNavigationMock());

let saved: typeof testSavedRecommendation;
let bodies: unknown[];

beforeEach(() => {
  navigation.reset();
  saved = { ...testSavedRecommendation };
  bodies = [];
  server.use(
    http.get("*/api/v1/intents", () => HttpResponse.json(testIntents)),
    http.get("*/api/v1/saved-recommendations/saved-1", () => HttpResponse.json(saved)),
    http.put("*/api/v1/saved-recommendations/saved-1/favourite", async ({ request }) => {
      const body = (await request.json()) as { favourite: boolean };
      bodies.push(body);
      saved = { ...saved, favourite: body.favourite };
      return HttpResponse.json(saved);
    }),
    http.put("*/api/v1/saved-recommendations/saved-1/feedback", async ({ request }) => {
      const body = (await request.json()) as { outcomes: string[]; comment?: string };
      bodies.push(body);
      saved = {
        ...saved,
        feedback: { outcomes: body.outcomes, comment: body.comment ?? null, updatedAt: "now" },
      };
      return HttpResponse.json(saved);
    }),
  );
});

describe("SavedScreen", () => {
  it("shows the snapshot with when and for which equipment it was saved", async () => {
    renderWithClient(<SavedScreen id="saved-1" />);
    expect(
      await screen.findByRole("heading", { name: "Saved settings: Balanced" }),
    ).toBeInTheDocument();
    expect(screen.getByText(/for Generic APS-C body with Generic 18–55/)).toBeInTheDocument();
    expect(screen.getByRole("list", { name: "Recommended settings" })).toBeInTheDocument();
    expect(screen.queryByText(/Settings may differ/)).not.toBeInTheDocument();
  });

  it("says settings may differ when the engine has changed since", async () => {
    saved = { ...saved, currentEngineVersion: "photography-engine.v2" };
    renderWithClient(<SavedScreen id="saved-1" />);
    expect(
      await screen.findByText(/Settings may differ if you get them again/),
    ).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Get settings again" })).toHaveAttribute(
      "href",
      "/history/analysis?id=analysis-1",
    );
  });

  it("stars and unstars", async () => {
    const user = userEvent.setup();
    renderWithClient(<SavedScreen id="saved-1" />);
    await user.click(await screen.findByRole("button", { name: "Star" }));
    expect(await screen.findByRole("button", { name: "Starred" })).toHaveAttribute(
      "aria-pressed",
      "true",
    );
    await user.click(screen.getByRole("button", { name: "Starred" }));
    await screen.findByRole("button", { name: "Star" });
    expect(bodies).toEqual([{ favourite: true }, { favourite: false }]);
  });

  it("keeps “It worked” on its own and sends the feedback", async () => {
    const user = userEvent.setup();
    renderWithClient(<SavedScreen id="saved-1" />);
    await user.click(await screen.findByRole("button", { name: "Send feedback" }));
    expect(await screen.findByText("Choose at least one outcome.")).toBeInTheDocument();

    await user.click(screen.getByRole("checkbox", { name: "Too dark" }));
    await user.click(screen.getByRole("checkbox", { name: "It worked" }));
    expect(screen.getByRole("checkbox", { name: "Too dark" })).not.toBeChecked();
    await user.click(screen.getByRole("checkbox", { name: "Too much noise" }));
    expect(screen.getByRole("checkbox", { name: "It worked" })).not.toBeChecked();
    await user.click(screen.getByRole("checkbox", { name: "Subject blurry" }));
    await user.type(screen.getByLabelText("Comment (optional)"), " Indoors ");
    await user.click(screen.getByRole("button", { name: "Send feedback" }));

    expect(await screen.findByText(/your feedback is saved/)).toBeInTheDocument();
    expect(bodies).toEqual([
      { outcomes: ["TOO_MUCH_NOISE", "SUBJECT_BLURRY"], comment: "Indoors" },
    ]);
    expect(screen.getByRole("button", { name: "Update feedback" })).toBeInTheDocument();
  });

  it("refuses a comment over 500 characters before sending", async () => {
    const user = userEvent.setup();
    renderWithClient(<SavedScreen id="saved-1" />);
    await user.click(await screen.findByRole("checkbox", { name: "Too bright" }));
    await user.click(screen.getByLabelText("Comment (optional)"));
    await user.paste("x".repeat(501));
    await user.click(screen.getByRole("button", { name: "Send feedback" }));
    expect(await screen.findByText(/Keep the comment under 500/)).toBeInTheDocument();
    expect(bodies).toHaveLength(0);
  });

  it("shows earlier feedback and deletes the saved settings", async () => {
    const user = userEvent.setup();
    saved = {
      ...saved,
      feedback: { outcomes: ["TOO_DARK"], comment: "Dusk", updatedAt: "2026-12-17T13:00:00Z" },
    };
    let deleted = false;
    server.use(
      http.delete("*/api/v1/saved-recommendations/saved-1", () => {
        deleted = true;
        return new HttpResponse(null, { status: 204 });
      }),
    );
    renderWithClient(<SavedScreen id="saved-1" />);
    expect(await screen.findByRole("checkbox", { name: "Too dark" })).toBeChecked();
    expect(screen.getByLabelText("Comment (optional)")).toHaveValue("Dusk");

    await user.click(screen.getByRole("button", { name: "Delete saved settings" }));
    await user.click(screen.getByRole("button", { name: "Delete permanently" }));
    await waitFor(() =>
      expect(navigation.router.replace).toHaveBeenCalledWith("/history/analysis?id=analysis-1"),
    );
    expect(deleted).toBe(true);
  });
});
