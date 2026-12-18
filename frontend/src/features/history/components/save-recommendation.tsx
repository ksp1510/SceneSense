"use client";

import { Bookmark, Check } from "lucide-react";
import Link from "next/link";
import { FormAlert } from "@/components/common/form-alert";
import { Button } from "@/components/ui/button";
import type { RecommendationInput } from "@/features/recommendations/api";
import { userMessage } from "@/lib/api/errors";
import { useSaveRecommendation } from "../hooks";

/**
 * Keeps the recommendation on screen (H2). Sends the request that produced it; the server runs
 * the engine again and stores what it returns, so nothing the browser holds is trusted.
 */
export function SaveRecommendation({ input }: { input: RecommendationInput }) {
  const save = useSaveRecommendation();

  if (save.data) {
    return (
      <p role="status" className="flex items-center gap-2 text-sm">
        <Check className="size-4 text-primary" aria-hidden />
        Saved.{" "}
        <Link
          href={`/history/saved?id=${encodeURIComponent(save.data.id)}`}
          className="underline underline-offset-4"
        >
          View saved settings
        </Link>
      </p>
    );
  }
  return (
    <div className="grid gap-2">
      <FormAlert message={save.error ? userMessage(save.error) : null} />
      <Button
        variant="outline"
        className="h-11"
        disabled={save.isPending}
        onClick={() => save.mutate(input)}
      >
        <Bookmark aria-hidden />
        {save.isPending ? "Saving…" : "Save these settings"}
      </Button>
    </div>
  );
}
