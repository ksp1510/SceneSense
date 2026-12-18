"use client";

import { zodResolver } from "@hookform/resolvers/zod";
import { useId } from "react";
import { Controller, useForm, useWatch } from "react-hook-form";
import { FormAlert } from "@/components/common/form-alert";
import { Button } from "@/components/ui/button";
import { Label } from "@/components/ui/label";
import { characterCount } from "@/features/analysis/schemas";
import { userMessage } from "@/lib/api/errors";
import { useSetFeedback } from "../hooks";
import { feedbackOutcomeLabels } from "../labels";
import {
  FEEDBACK_OUTCOMES,
  feedbackFormSchema,
  MAX_COMMENT_LENGTH,
  type FeedbackFormValues,
  type FeedbackOutcome,
  type SavedRecommendation,
} from "../schemas";

/**
 * "How did it turn out?" (PRD FR-09, H8). Stored for review; it never changes recommendations.
 */
export function FeedbackForm({ saved }: { saved: SavedRecommendation }) {
  const ids = useId();
  const send = useSetFeedback(saved.id);
  const known = (saved.feedback?.outcomes ?? []).filter((o): o is FeedbackOutcome =>
    (FEEDBACK_OUTCOMES as readonly string[]).includes(o),
  );
  const form = useForm<FeedbackFormValues>({
    resolver: zodResolver(feedbackFormSchema),
    values: { outcomes: known, comment: saved.feedback?.comment ?? "" },
  });
  const comment = useWatch({ control: form.control, name: "comment" }) ?? "";
  const outcomesError = form.formState.errors.outcomes?.message;
  const commentError = form.formState.errors.comment?.message;

  return (
    <form
      noValidate
      aria-labelledby={`${ids}-title`}
      className="grid gap-3 rounded-xl border border-border bg-card p-4"
      onSubmit={form.handleSubmit((values) => {
        const trimmed = values.comment.trim();
        send.mutate({ outcomes: values.outcomes, comment: trimmed === "" ? undefined : trimmed });
      })}
    >
      <h2 id={`${ids}-title`} className="text-sm font-medium">
        How did it turn out?
      </h2>
      <Controller
        control={form.control}
        name="outcomes"
        render={({ field }) => (
          <fieldset
            className="grid gap-2"
            aria-invalid={outcomesError ? true : undefined}
            aria-describedby={outcomesError ? `${ids}-outcomes-error` : undefined}
          >
            <legend className="sr-only">Outcome</legend>
            {FEEDBACK_OUTCOMES.map((outcome) => {
              const checked = field.value.includes(outcome);
              return (
                <label key={outcome} className="flex items-center gap-2 text-sm">
                  <input
                    type="checkbox"
                    className="size-4 accent-primary"
                    checked={checked}
                    onChange={() => {
                      if (checked) {
                        field.onChange(field.value.filter((o) => o !== outcome));
                      } else if (outcome === "WORKED") {
                        // "It worked" stands alone.
                        field.onChange(["WORKED"]);
                      } else {
                        field.onChange([...field.value.filter((o) => o !== "WORKED"), outcome]);
                      }
                    }}
                  />
                  {feedbackOutcomeLabels[outcome]}
                </label>
              );
            })}
          </fieldset>
        )}
      />
      {outcomesError ? (
        <p id={`${ids}-outcomes-error`} role="alert" className="text-xs text-destructive">
          {outcomesError}
        </p>
      ) : null}

      <div className="grid gap-1.5">
        <Label htmlFor={`${ids}-comment`}>Comment (optional)</Label>
        <textarea
          id={`${ids}-comment`}
          rows={2}
          aria-invalid={commentError ? true : undefined}
          aria-describedby={`${ids}-comment-hint`}
          className="min-h-16 w-full rounded-lg border border-input bg-input/30 px-2.5 py-2 text-base outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50 aria-invalid:border-destructive/50 md:text-sm"
          {...form.register("comment")}
        />
        <p id={`${ids}-comment-hint`} className="flex justify-between gap-3 text-xs">
          <span
            className={commentError ? "text-destructive" : "text-muted-foreground"}
            role={commentError ? "alert" : undefined}
          >
            {commentError ?? "Feedback is kept for review. It doesn't change your settings."}
          </span>
          <span className="font-mono text-muted-foreground tabular-nums">
            {characterCount(comment.trim())}/{MAX_COMMENT_LENGTH}
          </span>
        </p>
      </div>

      <FormAlert message={send.error ? userMessage(send.error) : null} />
      {send.isSuccess && !form.formState.isDirty ? (
        <p role="status" className="text-sm text-primary">
          Thanks, your feedback is saved.
        </p>
      ) : null}
      <Button type="submit" className="h-11" disabled={send.isPending}>
        {send.isPending ? "Saving…" : saved.feedback ? "Update feedback" : "Send feedback"}
      </Button>
    </form>
  );
}
