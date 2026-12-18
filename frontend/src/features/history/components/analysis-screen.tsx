"use client";

import { ArrowLeft, Bookmark, Columns2, MessageSquare, Star } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useId, useState } from "react";
import { ConfirmDelete } from "@/components/common/confirm-delete";
import { SelectField } from "@/components/common/select-field";
import { FormAlert } from "@/components/common/form-alert";
import { SceneFactsView } from "@/features/analysis/components/scene-facts-view";
import type { SavedSummary } from "@/features/analysis/schemas";
import { RecommendationPanel } from "@/features/recommendations/components/recommendation-panel";
import { userMessage } from "@/lib/api/errors";
import { useAnalysis, useDeleteAnalysis, useDeleteThumbnail } from "../hooks";
import { HistoryThumbnail } from "./history-thumbnail";
import { formatWhen } from "../labels";
import { useIntentName } from "./intent-name";
import { LoadProblem } from "./not-in-history";
import { NoteEditor } from "./note-editor";

/** One analysis from History (`/history/analysis?id=`): facts, note, saved settings, deletion. */
export function AnalysisScreen({ id }: { id: string }) {
  const analysis = useAnalysis(id);
  const removeThumbnail = useDeleteThumbnail(id);
  const remove = useDeleteAnalysis();
  const router = useRouter();

  if (id === "") {
    return <LoadProblem error={null} what="analysis" />;
  }
  if (analysis.isError) {
    return <LoadProblem error={analysis.error} what="analysis" />;
  }
  if (!analysis.data) {
    return <p className="text-sm text-muted-foreground">Loading…</p>;
  }
  const data = analysis.data;
  const error = remove.error ?? removeThumbnail.error;

  return (
    <section aria-labelledby="analysis-title" className="grid gap-5">
      <Link
        href="/history"
        className="inline-flex items-center gap-1 text-sm text-muted-foreground"
      >
        <ArrowLeft className="size-4" aria-hidden />
        History
      </Link>
      <div className="grid gap-1">
        <h1 id="analysis-title" className="text-2xl font-semibold tracking-tight">
          Scene analysis
        </h1>
        <p className="font-mono text-xs text-muted-foreground">
          <time dateTime={data.createdAt}>{formatWhen(data.createdAt)}</time>
        </p>
      </div>

      <SceneFactsView
        analysis={data}
        image={
          <HistoryThumbnail
            analysisId={id}
            hasThumbnail={data.hasThumbnail}
            className="aspect-square w-20"
            alt="Thumbnail of the analysed frame"
          />
        }
      />

      <div className="grid gap-4 rounded-xl border border-border bg-card p-4">
        <NoteEditor analysisId={id} note={data.note} />
      </div>

      <SavedList saved={data.savedRecommendations} />

      <RecommendationPanel sceneAnalysisId={id} />

      <section aria-label="Delete" className="grid gap-3 border-t border-border pt-4">
        <FormAlert message={error ? userMessage(error) : null} />
        {data.hasThumbnail ? (
          <ConfirmDelete
            label="Delete thumbnail"
            question="Delete the thumbnail? The analysis and its settings stay."
            confirmLabel="Delete thumbnail"
            pending={removeThumbnail.isPending}
            onConfirm={() => removeThumbnail.mutate()}
            className="h-9 justify-self-start"
          />
        ) : null}
        <ConfirmDelete
          label="Delete analysis"
          question={`Delete this analysis${
            data.savedRecommendations.length > 0
              ? ` and its ${data.savedRecommendations.length} saved ${
                  data.savedRecommendations.length === 1 ? "setting" : "settings"
                }`
              : ""
          }, with its note${data.hasThumbnail ? " and thumbnail" : ""}? This can't be undone.`}
          pending={remove.isPending}
          onConfirm={() => remove.mutate(id, { onSuccess: () => router.replace("/history") })}
          className="h-9 justify-self-start"
        />
      </section>
    </section>
  );
}

function SavedList({ saved }: { saved: SavedSummary[] }) {
  const intentName = useIntentName();
  return (
    <section aria-labelledby="saved-title" className="grid gap-3">
      <h2 id="saved-title" className="flex items-center gap-2 text-sm font-medium">
        <Bookmark className="size-4" aria-hidden />
        Saved settings
      </h2>
      {saved.length === 0 ? (
        <p className="text-sm text-muted-foreground">
          None saved for this scene. Get settings below and tap Save to keep them.
        </p>
      ) : (
        <ul className="grid gap-2">
          {saved.map((s) => (
            <li key={s.id}>
              <Link
                href={`/history/saved?id=${encodeURIComponent(s.id)}`}
                className="grid gap-0.5 rounded-xl border border-border bg-card p-3 text-sm outline-none hover:bg-muted focus-visible:ring-3 focus-visible:ring-ring/50"
              >
                <span className="flex items-center justify-between gap-2 font-medium">
                  {intentName(s.intent)}
                  <span className="flex items-center gap-2 text-muted-foreground">
                    {s.hasFeedback ? (
                      <MessageSquare className="size-4" aria-label="Has feedback" />
                    ) : null}
                    {s.favourite ? (
                      <Star className="size-4 fill-primary text-primary" aria-label="Starred" />
                    ) : null}
                  </span>
                </span>
                <span className="text-muted-foreground">{s.equipmentLabel}</span>
                <time dateTime={s.createdAt} className="font-mono text-xs text-muted-foreground">
                  {formatWhen(s.createdAt)}
                </time>
              </Link>
            </li>
          ))}
        </ul>
      )}
      {saved.length >= 2 ? <ComparePicker saved={saved} /> : null}
    </section>
  );
}

/** Choose two saved settings of this scene to compare; the newest two to start with. */
function ComparePicker({ saved }: { saved: SavedSummary[] }) {
  const ids = useId();
  const intentName = useIntentName();
  const [a, setA] = useState(saved[1].id);
  const [b, setB] = useState(saved[0].id);
  const options = saved.map((s) => ({
    value: s.id,
    label: `${intentName(s.intent)} · ${formatWhen(s.createdAt)}`,
  }));
  const same = a === b;
  return (
    <div className="grid gap-3 rounded-xl border border-border bg-card p-4">
      <div className="grid gap-3 sm:grid-cols-2">
        <SelectField
          id={`${ids}-a`}
          label="Compare A"
          options={options}
          value={a}
          onChange={(e) => setA(e.target.value)}
        />
        <SelectField
          id={`${ids}-b`}
          label="With B"
          options={options}
          value={b}
          onChange={(e) => setB(e.target.value)}
          error={same ? "Choose two different saved settings." : undefined}
        />
      </div>
      {same ? null : (
        <Link
          href={`/history/compare?a=${encodeURIComponent(a)}&b=${encodeURIComponent(b)}`}
          className="inline-flex h-9 items-center gap-1.5 justify-self-start rounded-lg border border-border px-3 text-sm outline-none hover:bg-muted focus-visible:ring-3 focus-visible:ring-ring/50"
        >
          <Columns2 className="size-4" aria-hidden />
          Compare
        </Link>
      )}
    </div>
  );
}
