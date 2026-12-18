import type { FeedbackOutcome } from "./schemas";

export const feedbackOutcomeLabels: Record<FeedbackOutcome, string> = {
  WORKED: "It worked",
  TOO_BRIGHT: "Too bright",
  TOO_DARK: "Too dark",
  SUBJECT_BLURRY: "Subject blurry",
  BACKGROUND_NOT_BLURRED_ENOUGH: "Background not blurred enough",
  SUBJECT_OUT_OF_FOCUS: "Subject out of focus",
  TOO_MUCH_NOISE: "Too much noise",
};

/** "18 Dec 2026, 16:35" in the user's locale and time zone. */
export function formatWhen(iso: string, locale?: string): string {
  return new Intl.DateTimeFormat(locale, { dateStyle: "medium", timeStyle: "short" }).format(
    new Date(iso),
  );
}
