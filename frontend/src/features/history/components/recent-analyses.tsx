"use client";

import Link from "next/link";
import { useRecentHistory } from "../hooks";
import { HistoryListItem } from "./history-list-item";

/** Home: the three latest analyses. Hidden until there is one. */
export function RecentAnalyses() {
  const recent = useRecentHistory();
  const items = recent.data?.items ?? [];
  if (items.length === 0) {
    return null;
  }
  return (
    <section aria-labelledby="recent-title" className="grid gap-3">
      <div className="flex items-baseline justify-between gap-2">
        <h2 id="recent-title" className="text-sm font-medium">
          Recent scenes
        </h2>
        <Link
          href="/history"
          className="text-sm text-muted-foreground underline underline-offset-4"
        >
          All history
        </Link>
      </div>
      <ul className="grid gap-3">
        {items.map((item) => (
          <li key={item.id}>
            <HistoryListItem item={item} />
          </li>
        ))}
      </ul>
    </section>
  );
}
