import { z } from "zod";

/**
 * The knowledge API (docs/API-SPECIFICATION.md#knowledge-phase-6). Guides explain; they never set
 * or change a camera setting. A `DRAFT` guide has not been reviewed yet and is labelled as such.
 */
export const guideStatusSchema = z.enum(["DRAFT", "REVIEWED"]);
export type GuideStatus = z.infer<typeof guideStatusSchema>;

export const topicSchema = z.object({
  id: z.string(),
  title: z.string(),
  summary: z.string(),
  guides: z.array(
    z.object({
      slug: z.string(),
      title: z.string(),
      summary: z.string(),
      status: guideStatusSchema,
      version: z.number(),
    }),
  ),
});
export const topicsSchema = z.array(topicSchema);
export type Topic = z.infer<typeof topicSchema>;

export const sourceRefSchema = z.object({
  id: z.string(),
  title: z.string(),
  publisher: z.string().nullable(),
  url: z.string().nullable(),
  type: z.string(),
});
export type SourceRef = z.infer<typeof sourceRefSchema>;

const blockSchema = z.discriminatedUnion("type", [
  z.object({ type: z.literal("PARAGRAPH"), text: z.string(), items: z.null().optional() }),
  z.object({ type: z.literal("LIST"), items: z.array(z.string()), text: z.null().optional() }),
]);
export type GuideBlock = z.infer<typeof blockSchema>;

export const guideSchema = z.object({
  slug: z.string(),
  title: z.string(),
  topic: z.string(),
  summary: z.string(),
  status: guideStatusSchema,
  version: z.number(),
  sections: z.array(
    z.object({
      heading: z.string(),
      anchor: z.string(),
      blocks: z.array(blockSchema),
    }),
  ),
  sources: z.array(sourceRefSchema),
});
export type Guide = z.infer<typeof guideSchema>;

export const searchModeSchema = z.enum(["SEMANTIC_AND_KEYWORD", "KEYWORD_ONLY"]);

export const searchHitSchema = z.object({
  guideSlug: z.string(),
  guideTitle: z.string(),
  heading: z.string(),
  anchor: z.string(),
  excerpt: z.string(),
  status: guideStatusSchema,
  source: sourceRefSchema,
  matchedBy: z.array(z.enum(["SEMANTIC", "KEYWORD"])),
});
export type SearchHit = z.infer<typeof searchHitSchema>;

export const searchResultSchema = z.object({
  query: z.string(),
  mode: searchModeSchema,
  items: z.array(searchHitSchema),
});
export type SearchResult = z.infer<typeof searchResultSchema>;

export const relatedResultSchema = z.object({
  sceneAnalysisId: z.string(),
  intent: z.string(),
  mode: searchModeSchema,
  items: z.array(searchHitSchema),
});
export type RelatedResult = z.infer<typeof relatedResultSchema>;

export const citationSchema = z.object({
  number: z.number().int().positive(),
  guideSlug: z.string(),
  guideTitle: z.string(),
  heading: z.string(),
  anchor: z.string(),
  status: guideStatusSchema,
  source: sourceRefSchema,
});
export type Citation = z.infer<typeof citationSchema>;

/** An Ask SceneSense answer (PHASE-6-PLAN K8): cited paragraphs, or NOT_COVERED with none. */
export const answerResultSchema = z.object({
  question: z.string(),
  status: z.enum(["ANSWERED", "NOT_COVERED"]),
  mode: searchModeSchema,
  paragraphs: z.array(
    z.object({ text: z.string(), citations: z.array(z.number().int().positive()).min(1) }),
  ),
  citations: z.array(citationSchema),
  basedOnDrafts: z.boolean(),
});
export type AnswerResult = z.infer<typeof answerResultSchema>;

/** Question limits from the API. */
export const ASK_MIN = 3;
export const ASK_MAX = 300;

/** Search limits from the API (K10). */
export const SEARCH_MIN = 2;
export const SEARCH_MAX = 200;

/** Where a guide section lives in the app. */
export function guideHref(slug: string, anchor?: string): string {
  return `/learn/guide?slug=${encodeURIComponent(slug)}${anchor ? `#${anchor}` : ""}`;
}
