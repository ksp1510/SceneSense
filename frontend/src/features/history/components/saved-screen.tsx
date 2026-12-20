"use client";

import { ArrowLeft, Info, Star } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { ConfirmDelete } from "@/components/common/confirm-delete";
import { FormAlert } from "@/components/common/form-alert";
import { Button } from "@/components/ui/button";
import { RelatedReading } from "@/features/learn/components/related-reading";
import { RecommendationView } from "@/features/recommendations/components/recommendation-view";
import { userMessage } from "@/lib/api/errors";
import { useDeleteSaved, useSaved, useSetFavourite } from "../hooks";
import { formatWhen } from "../labels";
import { FeedbackForm } from "./feedback-form";
import { useIntentName } from "./intent-name";
import { LoadProblem } from "./not-in-history";

/** One saved recommendation (`/history/saved?id=`), exactly as it was when saved. */
export function SavedScreen({ id }: { id: string }) {
  const saved = useSaved(id);
  const star = useSetFavourite(id);
  const remove = useDeleteSaved();
  const intentName = useIntentName();
  const router = useRouter();

  if (id === "") {
    return <LoadProblem error={null} what="saved recommendation" />;
  }
  if (saved.isError) {
    return <LoadProblem error={saved.error} what="saved recommendation" />;
  }
  if (!saved.data) {
    return <p className="text-sm text-muted-foreground">Loading…</p>;
  }
  const data = saved.data;
  const analysisHref = `/history/analysis?id=${encodeURIComponent(data.sceneAnalysisId)}`;
  const error = star.error ?? remove.error;

  return (
    <section aria-labelledby="saved-title" className="grid gap-5">
      <Link
        href={analysisHref}
        className="inline-flex items-center gap-1 text-sm text-muted-foreground"
      >
        <ArrowLeft className="size-4" aria-hidden />
        Scene analysis
      </Link>
      <div className="flex items-start justify-between gap-3">
        <div className="grid gap-1">
          <h1 id="saved-title" className="text-2xl font-semibold tracking-tight">
            Saved settings: {intentName(data.intent)}
          </h1>
          <p className="text-sm text-muted-foreground">
            Saved <time dateTime={data.createdAt}>{formatWhen(data.createdAt)}</time> for{" "}
            {data.equipmentLabel}.
          </p>
        </div>
        <Button
          variant="outline"
          className="h-11 shrink-0"
          aria-pressed={data.favourite}
          disabled={star.isPending}
          onClick={() => star.mutate(!data.favourite)}
        >
          <Star className={data.favourite ? "fill-primary text-primary" : undefined} aria-hidden />
          {data.favourite ? "Starred" : "Star"}
        </Button>
      </div>

      {data.engineVersion !== data.currentEngineVersion ? (
        <p className="flex items-start gap-2 rounded-xl border border-border bg-card p-4 text-sm">
          <Info className="mt-0.5 size-4 shrink-0 text-primary" aria-hidden />
          <span>
            Settings may differ if you get them again today: SceneSense&apos;s settings engine has
            changed since these were saved.{" "}
            <Link href={analysisHref} className="underline underline-offset-4">
              Get settings again
            </Link>
          </span>
        </p>
      ) : null}

      <FormAlert message={error ? userMessage(error) : null} />

      <RecommendationView recommendation={data.recommendation} />

      <RelatedReading sceneAnalysisId={data.sceneAnalysisId} intent={data.intent} />

      <FeedbackForm saved={data} />

      <div className="border-t border-border pt-4">
        <ConfirmDelete
          label="Delete saved settings"
          question="Delete these saved settings and their feedback? The analysis stays. This can't be undone."
          pending={remove.isPending}
          onConfirm={() =>
            remove.mutate(
              { id, analysisId: data.sceneAnalysisId },
              { onSuccess: () => router.replace(analysisHref) },
            )
          }
        />
      </div>
    </section>
  );
}
