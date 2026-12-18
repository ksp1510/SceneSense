import { describe, expect, it } from "vitest";
import detail from "@/test/captured/analysis-detail.json";
import list from "@/test/captured/history-list.json";
import saved from "@/test/captured/saved-recommendation.json";
import { sceneAnalysisSchema } from "@/features/analysis/schemas";
import { historyPageSchema, savedRecommendationSchema } from "./schemas";

/** Real backend responses (src/test/captured/README.md) against the web app's schemas. */
describe("captured history responses", () => {
  it("parses the history list", () => {
    const page = historyPageSchema.parse(list);
    expect(page.total).toBe(2);
    expect(page.items[0]).toMatchObject({ hasThumbnail: true, savedCount: 1, favouriteCount: 1 });
    expect(page.nextCursor).toBeNull();
  });

  it("parses an analysis with its note and saved summaries", () => {
    const analysis = sceneAnalysisSchema.parse(detail);
    expect(analysis.note).toMatch(/Golden hour/);
    expect(analysis.hasThumbnail).toBe(true);
    expect(analysis.savedRecommendations[0]).toMatchObject({ favourite: true, hasFeedback: true });
  });

  it("parses a saved recommendation with its snapshot and feedback", () => {
    const s = savedRecommendationSchema.parse(saved);
    expect(s.recommendation.settings.length).toBeGreaterThan(0);
    expect(s.engineVersion).toBe(s.currentEngineVersion);
    expect(s.feedback?.outcomes).toEqual(["TOO_DARK", "TOO_MUCH_NOISE"]);
  });
});
