import { describe, expect, it } from "vitest";
import guide from "@/test/captured/knowledge-guide-aperture.json";
import related from "@/test/captured/knowledge-related.json";
import search from "@/test/captured/knowledge-search.json";
import askAnswer from "@/test/captured/knowledge-ask-answer.json";
import askNotCovered from "@/test/captured/knowledge-ask-not-covered.json";
import askUnavailable from "@/test/captured/knowledge-ask-unavailable.json";
import topics from "@/test/captured/knowledge-topics.json";
import recommendation from "@/test/captured/recommendation-learn-more.json";
import { recommendationSchema } from "@/features/recommendations/schemas";
import {
  answerResultSchema,
  guideSchema,
  relatedResultSchema,
  searchResultSchema,
  topicsSchema,
} from "./schemas";

/** Real backend responses (src/test/captured/README.md) against the web app's schemas. */
describe("captured knowledge responses", () => {
  it("parses the topics, each with its draft guide", () => {
    const parsed = topicsSchema.parse(topics);
    expect(parsed).toHaveLength(15);
    expect(parsed.every((t) => t.guides.length > 0)).toBe(true);
    expect(parsed[0].guides[0].status).toBe("DRAFT");
  });

  it("parses a guide with its sections and sources", () => {
    const parsed = guideSchema.parse(guide);
    const blocks = parsed.sections.flatMap((s) => s.blocks);
    expect(blocks.some((b) => b.type === "PARAGRAPH")).toBe(true);
    expect(parsed.sources.filter((s) => s.url).length).toBeGreaterThan(0);
  });

  it("parses a keyword-only search and related reading", () => {
    expect(searchResultSchema.parse(search).mode).toBe("KEYWORD_ONLY");
    const parsed = relatedResultSchema.parse(related);
    expect(parsed.items.length).toBeLessThanOrEqual(3);
    expect(new Set(parsed.items.map((i) => i.guideSlug)).size).toBe(parsed.items.length);
  });

  it("parses a recommendation with Learn more links", () => {
    const parsed = recommendationSchema.parse(recommendation);
    expect(parsed.settings.every((s) => s.learnMore.length > 0)).toBe(true);
  });

  it("has the code the Ask screen expects when answers aren't set up", () => {
    expect(askUnavailable.status).toBe(503);
    expect(askUnavailable.code).toBe("ANSWER_UNAVAILABLE");
    expect(askUnavailable.detail).toContain("Searching the guides still works");
  });

  it("parses a real answer whose paragraphs cite listed sections, and a real not covered", () => {
    const answer = answerResultSchema.parse(askAnswer);
    expect(answer.status).toBe("ANSWERED");
    expect(answer.mode).toBe("SEMANTIC_AND_KEYWORD");
    const numbers = answer.citations.map((c) => c.number);
    expect(numbers).toEqual(numbers.map((_, i) => i + 1));
    expect(answer.paragraphs.flatMap((p) => p.citations).every((n) => numbers.includes(n))).toBe(
      true,
    );
    expect(answer.basedOnDrafts).toBe(true);
    const notCovered = answerResultSchema.parse(askNotCovered);
    expect(notCovered.status).toBe("NOT_COVERED");
    expect(notCovered.paragraphs).toEqual([]);
  });
});
