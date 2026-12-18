"use client";

import { zodResolver } from "@hookform/resolvers/zod";
import { useId } from "react";
import { useForm, useWatch } from "react-hook-form";
import { FormAlert } from "@/components/common/form-alert";
import { Button } from "@/components/ui/button";
import { Label } from "@/components/ui/label";
import { characterCount } from "@/features/analysis/schemas";
import { userMessage } from "@/lib/api/errors";
import { useSetNote } from "../hooks";
import { MAX_NOTE_LENGTH, noteFormSchema, type NoteFormValues } from "../schemas";

/** One note per analysis (H5). Saving an empty note clears it. */
export function NoteEditor({ analysisId, note }: { analysisId: string; note: string | null }) {
  const ids = useId();
  const save = useSetNote(analysisId);
  const form = useForm<NoteFormValues>({
    resolver: zodResolver(noteFormSchema),
    values: { note: note ?? "" },
  });
  const value = useWatch({ control: form.control, name: "note" }) ?? "";
  const error = form.formState.errors.note?.message;

  return (
    <form
      noValidate
      className="grid gap-2"
      onSubmit={form.handleSubmit((values) => save.mutate(values.note.trim()))}
    >
      <Label htmlFor={`${ids}-note`}>Note</Label>
      <textarea
        id={`${ids}-note`}
        rows={3}
        placeholder="What you shot, what you'd change next time"
        aria-invalid={error ? true : undefined}
        aria-describedby={`${ids}-hint`}
        className="min-h-20 w-full rounded-lg border border-input bg-input/30 px-2.5 py-2 text-base outline-none placeholder:text-muted-foreground focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50 aria-invalid:border-destructive/50 md:text-sm"
        {...form.register("note")}
      />
      <p id={`${ids}-hint`} className="flex justify-between gap-3 text-xs">
        <span
          className={error ? "text-destructive" : "text-muted-foreground"}
          role={error ? "alert" : undefined}
        >
          {error ?? (save.isSuccess && !form.formState.isDirty ? "Saved." : "Only you can see it.")}
        </span>
        <span className="font-mono text-muted-foreground tabular-nums">
          {characterCount(value.trim())}/{MAX_NOTE_LENGTH}
        </span>
      </p>
      <FormAlert message={save.error ? userMessage(save.error) : null} />
      <Button
        type="submit"
        variant="outline"
        className="h-9 justify-self-start"
        disabled={save.isPending || !form.formState.isDirty}
      >
        {save.isPending ? "Saving…" : "Save note"}
      </Button>
    </form>
  );
}
