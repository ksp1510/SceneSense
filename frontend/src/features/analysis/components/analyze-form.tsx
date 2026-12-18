"use client";

import { zodResolver } from "@hookform/resolvers/zod";
import { ScanSearch } from "lucide-react";
import { useForm, useWatch } from "react-hook-form";
import { Button } from "@/components/ui/button";
import { Label } from "@/components/ui/label";
import {
  analyzeFormSchema,
  characterCount,
  MAX_CONTEXT_LENGTH,
  type AnalyzeFormValues,
} from "../schemas";

/** An optional description of the scene, and the Analyze action. */
export function AnalyzeForm({
  defaultContext = "",
  onAnalyze,
}: {
  defaultContext?: string;
  onAnalyze: (additionalContext: string, keepThumbnail: boolean) => void;
}) {
  const form = useForm<AnalyzeFormValues>({
    resolver: zodResolver(analyzeFormSchema),
    defaultValues: { additionalContext: defaultContext, keepThumbnail: false },
  });
  const context = useWatch({ control: form.control, name: "additionalContext" }) ?? "";
  const error = form.formState.errors.additionalContext?.message;
  const count = characterCount(context.trim());

  return (
    <form
      noValidate
      aria-label="Analyse this frame"
      className="grid gap-3"
      onSubmit={form.handleSubmit((values) =>
        onAnalyze(values.additionalContext.trim(), values.keepThumbnail),
      )}
    >
      <div className="grid gap-1.5">
        <Label htmlFor="additionalContext">Describe the scene (optional)</Label>
        <textarea
          id="additionalContext"
          rows={2}
          placeholder="For example: kids playing football, I want the action sharp"
          aria-invalid={error ? true : undefined}
          aria-describedby={error ? "additionalContext-error" : "additionalContext-hint"}
          className="min-h-16 w-full rounded-lg border border-input bg-input/30 px-2.5 py-2 text-base outline-none placeholder:text-muted-foreground focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50 aria-invalid:border-destructive/50 aria-invalid:ring-3 aria-invalid:ring-destructive/40 md:text-sm"
          {...form.register("additionalContext")}
        />
        {error ? (
          <p id="additionalContext-error" role="alert" className="text-xs text-destructive">
            {error}
          </p>
        ) : (
          <p
            id="additionalContext-hint"
            className="flex justify-between gap-3 text-xs text-muted-foreground"
          >
            <span>Anything the frame can&apos;t show, such as what you want to achieve.</span>
            <span className="font-mono tabular-nums">
              {count}/{MAX_CONTEXT_LENGTH}
            </span>
          </p>
        )}
      </div>
      <label className="flex items-start gap-2 text-sm">
        <input
          type="checkbox"
          className="mt-0.5 size-4 accent-primary"
          aria-describedby="keepThumbnail-hint"
          {...form.register("keepThumbnail")}
        />
        <span className="grid gap-0.5">
          <span>Keep a small thumbnail in my history</span>
          <span id="keepThumbnail-hint" className="text-xs text-muted-foreground">
            A 320-pixel copy, kept with this analysis until you delete it. The full frame is never
            kept.
          </span>
        </span>
      </label>
      <Button type="submit" className="h-11">
        <ScanSearch aria-hidden />
        Analyze scene
      </Button>
    </form>
  );
}
