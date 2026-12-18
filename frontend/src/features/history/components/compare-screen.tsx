"use client";

import { ArrowLeft, Info } from "lucide-react";
import Link from "next/link";
import { useId, useState } from "react";
import { compareRecommendations } from "../compare";
import { useSaved } from "../hooks";
import { formatWhen } from "../labels";
import type { SavedRecommendation } from "../schemas";
import { useIntentName } from "./intent-name";
import { LoadProblem } from "./not-in-history";

/**
 * Two saved recommendations of one scene, side by side (`/history/compare?a=…&b=…`). Rows whose
 * values differ are marked in words as well as colour.
 */
export function CompareScreen({ a, b }: { a: string; b: string }) {
  const first = useSaved(a);
  const second = useSaved(b);

  if (a === "" || b === "") {
    return <LoadProblem error={null} what="saved recommendation" />;
  }
  if (first.isError || second.isError) {
    return <LoadProblem error={first.error ?? second.error} what="saved recommendation" />;
  }
  if (!first.data || !second.data) {
    return <p className="text-sm text-muted-foreground">Loading…</p>;
  }
  return <Comparison a={first.data} b={second.data} />;
}

function Comparison({ a, b }: { a: SavedRecommendation; b: SavedRecommendation }) {
  const ids = useId();
  const intentName = useIntentName();
  const [onlyDifferences, setOnlyDifferences] = useState(false);
  const analysisHref = `/history/analysis?id=${encodeURIComponent(a.sceneAnalysisId)}`;

  const back = (
    <Link
      href={analysisHref}
      className="inline-flex items-center gap-1 text-sm text-muted-foreground"
    >
      <ArrowLeft className="size-4" aria-hidden />
      Scene analysis
    </Link>
  );
  if (a.sceneAnalysisId !== b.sceneAnalysisId) {
    return (
      <section className="grid gap-4">
        {back}
        <p role="alert" className="text-sm">
          These saved settings are for different scenes. Compare two saved for the same scene.
        </p>
      </section>
    );
  }
  if (a.id === b.id) {
    return (
      <section className="grid gap-4">
        {back}
        <p role="alert" className="text-sm">
          That&apos;s the same saved settings twice. Choose two different ones.
        </p>
      </section>
    );
  }

  const rows = compareRecommendations(a.recommendation, b.recommendation);
  const differences = rows.filter((r) => r.differs).length;
  const shown = onlyDifferences ? rows.filter((r) => r.differs) : rows;
  const column = (s: SavedRecommendation, letter: string) => ({
    letter,
    title: intentName(s.intent),
    saved: s.createdAt,
    href: `/history/saved?id=${encodeURIComponent(s.id)}`,
  });
  const columns = [column(a, "A"), column(b, "B")];

  return (
    <section aria-labelledby={`${ids}-title`} className="grid gap-5">
      {back}
      <div className="grid gap-1">
        <h1 id={`${ids}-title`} className="text-2xl font-semibold tracking-tight">
          Compare saved settings
        </h1>
        <p className="text-sm text-muted-foreground" role="status">
          {differences === 0
            ? "The two are the same."
            : `${differences} ${differences === 1 ? "difference" : "differences"}.`}
        </p>
      </div>

      <dl className="grid grid-cols-2 gap-3 text-sm">
        {columns.map((c) => (
          <div key={c.letter} className="grid gap-0.5 rounded-xl border border-border bg-card p-3">
            <dt className="font-mono text-xs text-muted-foreground">{c.letter}</dt>
            <dd className="grid gap-0.5">
              <Link href={c.href} className="font-medium underline underline-offset-4">
                {c.title}
              </Link>
              <time dateTime={c.saved} className="font-mono text-xs text-muted-foreground">
                {formatWhen(c.saved)}
              </time>
            </dd>
          </div>
        ))}
      </dl>

      {a.engineVersion !== b.engineVersion ? (
        <p className="flex items-start gap-2 rounded-xl border border-border bg-card p-4 text-sm">
          <Info className="mt-0.5 size-4 shrink-0 text-primary" aria-hidden />
          These were saved with different versions of the settings engine, which can explain some
          differences.
        </p>
      ) : null}

      <label className="flex items-center gap-2 text-sm">
        <input
          type="checkbox"
          className="size-4 accent-primary"
          checked={onlyDifferences}
          onChange={(e) => setOnlyDifferences(e.target.checked)}
        />
        Show only differences
      </label>

      <div className="overflow-x-auto rounded-xl border border-border">
        <table className="w-full text-sm">
          <caption className="sr-only">Settings A and B side by side</caption>
          <thead className="bg-card text-left text-xs text-muted-foreground">
            <tr>
              <th scope="col" className="p-3 font-medium">
                Setting
              </th>
              <th scope="col" className="p-3 font-medium">
                A
              </th>
              <th scope="col" className="p-3 font-medium">
                B
              </th>
            </tr>
          </thead>
          <tbody>
            {shown.map((r) => (
              <tr
                key={r.key}
                data-differs={r.differs || undefined}
                className={`border-t border-border align-top ${r.differs ? "bg-primary/10" : ""}`}
              >
                <th scope="row" className="p-3 text-left font-normal text-muted-foreground">
                  {r.label}
                  {r.differs ? " " : null}
                  {r.differs ? (
                    <span className="ml-1 rounded-full bg-primary/20 px-1.5 py-0.5 text-xs text-primary">
                      Differs
                    </span>
                  ) : null}
                </th>
                <td className="p-3 font-mono">{r.a ?? "—"}</td>
                <td className="p-3 font-mono">{r.b ?? "—"}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <p className="text-xs text-muted-foreground">
        Each column is the recommendation as it was saved. Open one for its explanations.
      </p>
    </section>
  );
}
