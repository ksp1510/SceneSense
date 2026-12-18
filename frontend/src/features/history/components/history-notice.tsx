"use client";

import { History } from "lucide-react";
import Link from "next/link";
import { useEffect } from "react";
import { ConfirmDelete } from "@/components/common/confirm-delete";
import { FormAlert } from "@/components/common/form-alert";
import { userMessage } from "@/lib/api/errors";
import { useDeleteAnalysis, useRefreshHistoryLists } from "../hooks";

/**
 * Under a fresh analysis: it is in the user's history (H1), with a way to delete it at once.
 */
export function HistoryNotice({
  analysisId,
  hasThumbnail,
  thumbnailFailed,
  onDeleted,
}: {
  analysisId: string;
  hasThumbnail: boolean;
  thumbnailFailed: boolean;
  onDeleted: () => void;
}) {
  const refreshLists = useRefreshHistoryLists();
  const remove = useDeleteAnalysis();

  // The new analysis belongs at the top of History and Home.
  useEffect(() => {
    refreshLists();
    // eslint-disable-next-line react-hooks/exhaustive-deps -- once per analysis
  }, [analysisId]);

  return (
    <div className="grid gap-2 rounded-xl border border-border bg-card p-4 text-sm">
      <p className="flex items-center gap-2">
        <History className="size-4 text-primary" aria-hidden />
        <span>
          Saved to your{" "}
          <Link
            href={`/history/analysis?id=${encodeURIComponent(analysisId)}`}
            className="underline underline-offset-4"
          >
            history
          </Link>
          {hasThumbnail ? ", with a small thumbnail" : ", without the photo"}.
        </span>
      </p>
      {thumbnailFailed ? (
        <p className="text-muted-foreground">
          This browser couldn&apos;t make a thumbnail, so none was kept.
        </p>
      ) : null}
      <FormAlert message={remove.error ? userMessage(remove.error) : null} />
      <ConfirmDelete
        label="Delete from history"
        question="Delete this analysis from your history? This can't be undone."
        pending={remove.isPending}
        onConfirm={() => remove.mutate(analysisId, { onSuccess: onDeleted })}
        className="h-9 justify-self-start"
      />
    </div>
  );
}
