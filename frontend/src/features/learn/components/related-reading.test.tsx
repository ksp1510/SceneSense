import { render, screen, within } from "@testing-library/react";
import { http, HttpResponse } from "msw";
import { describe, expect, it } from "vitest";
import { RecommendationView } from "@/features/recommendations/components/recommendation-view";
import { testRecommendation, testSearchHit } from "@/test/fixtures";
import { server } from "@/test/msw-server";
import { renderWithClient } from "@/test/render";
import { RelatedReading } from "./related-reading";

describe("Learn more and related reading", () => {
  it("links a setting to its guide sections, marking drafts", () => {
    render(<RecommendationView recommendation={testRecommendation} />);
    const aperture = screen.getByRole("article", { name: "Aperture" });
    const links = within(aperture).getByRole("list", { name: "Learn more about Aperture" });
    expect(within(links).getByRole("link", { name: "A moderate aperture" })).toHaveAttribute(
      "href",
      "/learn/guide?slug=landscape#aperture",
    );
    expect(links).toHaveTextContent("not yet reviewed");
    // No links, no heading.
    const iso = screen.getByRole("article", { name: "ISO" });
    expect(within(iso).queryByText("Learn more")).not.toBeInTheDocument();
  });

  it("shows up to three sections for the scene and intent", async () => {
    let query: URLSearchParams | undefined;
    server.use(
      http.get("*/api/v1/knowledge/related", ({ request }) => {
        query = new URL(request.url).searchParams;
        return HttpResponse.json({
          sceneAnalysisId: "analysis-1",
          intent: "BOKEH",
          mode: "KEYWORD_ONLY",
          items: [testSearchHit("background-blur"), testSearchHit("depth-of-field")],
        });
      }),
    );
    renderWithClient(<RelatedReading sceneAnalysisId="analysis-1" intent="BOKEH" />);
    const list = await screen.findByRole("list", { name: "Guide sections for this scene" });
    expect(within(list).getAllByRole("link")).toHaveLength(2);
    expect(screen.getByRole("heading", { name: "Related reading" })).toBeInTheDocument();
    expect(query?.get("sceneAnalysisId")).toBe("analysis-1");
    expect(query?.get("intent")).toBe("BOKEH");
  });

  it("stays out of the way when there is nothing to show", async () => {
    server.use(
      http.get("*/api/v1/knowledge/related", () =>
        HttpResponse.json({
          sceneAnalysisId: "a",
          intent: "BALANCED",
          mode: "KEYWORD_ONLY",
          items: [],
        }),
      ),
    );
    const { container } = renderWithClient(
      <RelatedReading sceneAnalysisId="a" intent="BALANCED" />,
    );
    await new Promise((r) => setTimeout(r, 50));
    expect(container).toBeEmptyDOMElement();
  });
});
