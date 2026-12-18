import { z } from "zod";
import { characterCount } from "@/features/analysis/schemas";
import { recommendationSchema } from "@/features/recommendations/schemas";

/** Limits the API enforces (scenesense.history.*), counted in characters as the server does. */
export const MAX_NOTE_LENGTH = 1000;
export const MAX_COMMENT_LENGTH = 500;

export const historyItemSchema = z.object({
  id: z.string(),
  createdAt: z.string(),
  sceneCategory: z.string(),
  primarySubject: z.string(),
  hasThumbnail: z.boolean(),
  noteExcerpt: z.string().nullable(),
  savedCount: z.number().int(),
  favouriteCount: z.number().int(),
});

export const historyPageSchema = z.object({
  items: z.array(historyItemSchema),
  nextCursor: z.string().nullable(),
  total: z.number().int(),
});

/** PRD FR-09. WORKED stands alone; the others can be combined. */
export const FEEDBACK_OUTCOMES = [
  "WORKED",
  "TOO_BRIGHT",
  "TOO_DARK",
  "SUBJECT_BLURRY",
  "BACKGROUND_NOT_BLURRED_ENOUGH",
  "SUBJECT_OUT_OF_FOCUS",
  "TOO_MUCH_NOISE",
] as const;
export type FeedbackOutcome = (typeof FEEDBACK_OUTCOMES)[number];

export const feedbackSchema = z.object({
  outcomes: z.array(z.string()),
  comment: z.string().nullable(),
  updatedAt: z.string(),
});

export const savedRecommendationSchema = z.object({
  id: z.string(),
  sceneAnalysisId: z.string(),
  createdAt: z.string(),
  updatedAt: z.string(),
  favourite: z.boolean(),
  intent: z.string(),
  equipmentLabel: z.string(),
  engineVersion: z.string(),
  currentEngineVersion: z.string(),
  request: z.record(z.string(), z.unknown()),
  recommendation: recommendationSchema,
  feedback: feedbackSchema.nullable(),
});

export type HistoryItem = z.infer<typeof historyItemSchema>;
export type HistoryPage = z.infer<typeof historyPageSchema>;
export type SavedRecommendation = z.infer<typeof savedRecommendationSchema>;

export const noteFormSchema = z.object({
  note: z.string().refine((value) => characterCount(value.trim()) <= MAX_NOTE_LENGTH, {
    message: `Keep the note under ${MAX_NOTE_LENGTH} characters.`,
  }),
});
export type NoteFormValues = z.infer<typeof noteFormSchema>;

export const feedbackFormSchema = z
  .object({
    outcomes: z.array(z.enum(FEEDBACK_OUTCOMES)).min(1, "Choose at least one outcome."),
    comment: z.string().refine((value) => characterCount(value.trim()) <= MAX_COMMENT_LENGTH, {
      message: `Keep the comment under ${MAX_COMMENT_LENGTH} characters.`,
    }),
  })
  .refine((v) => !(v.outcomes.includes("WORKED") && v.outcomes.length > 1), {
    message: "“It worked” can't be combined with a problem.",
    path: ["outcomes"],
  });
export type FeedbackFormValues = z.infer<typeof feedbackFormSchema>;
