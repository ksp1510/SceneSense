import { screen } from "@testing-library/react";
import { http, HttpResponse } from "msw";
import { describe, expect, it } from "vitest";
import { testHistoryItem } from "@/test/fixtures";
import { server } from "@/test/msw-server";
import { renderWithClient } from "@/test/render";
import { RecentAnalyses } from "./recent-analyses";

describe("RecentAnalyses", () => {
  it("shows the three latest analyses on Home", async () => {
    let limit: string | null = null;
    server.use(
      http.get("*/api/v1/scene-analyses", ({ request }) => {
        limit = new URL(request.url).searchParams.get("limit");
        return HttpResponse.json({
          items: [testHistoryItem("a3"), testHistoryItem("a2"), testHistoryItem("a1")],
          nextCursor: "more",
          total: 7,
        });
      }),
    );
    renderWithClient(<RecentAnalyses />);
    expect(await screen.findByRole("heading", { name: "Recent scenes" })).toBeInTheDocument();
    expect(screen.getAllByRole("link", { name: /Landscape/ })).toHaveLength(3);
    expect(screen.getByRole("link", { name: "All history" })).toHaveAttribute("href", "/history");
    expect(limit).toBe("3");
  });

  it("shows nothing before the first analysis", async () => {
    server.use(
      http.get("*/api/v1/scene-analyses", () =>
        HttpResponse.json({ items: [], nextCursor: null, total: 0 }),
      ),
    );
    const { container } = renderWithClient(<RecentAnalyses />);
    await new Promise((r) => setTimeout(r, 50));
    expect(container).toBeEmptyDOMElement();
  });
});
