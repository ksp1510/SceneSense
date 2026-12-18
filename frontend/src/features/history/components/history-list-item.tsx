import { Bookmark, Star } from "lucide-react";
import Link from "next/link";
import { formatWhen } from "../labels";
import type { HistoryItem } from "../schemas";
import { HistoryThumbnail } from "./history-thumbnail";
import { sceneLabel } from "./scene-label";

export function HistoryListItem({ item }: { item: HistoryItem }) {
  return (
    <Link
      href={`/history/analysis?id=${encodeURIComponent(item.id)}`}
      className="flex items-center gap-3 rounded-xl border border-border bg-card p-3 outline-none hover:bg-muted focus-visible:ring-3 focus-visible:ring-ring/50"
    >
      <HistoryThumbnail analysisId={item.id} hasThumbnail={item.hasThumbnail} />
      <span className="grid min-w-0 flex-1 gap-0.5 text-sm">
        <span className="font-medium">{sceneLabel(item.sceneCategory)}</span>
        <span className="truncate text-muted-foreground">{item.primarySubject}</span>
        {item.noteExcerpt ? <span className="truncate italic">{item.noteExcerpt}</span> : null}
        <span className="flex flex-wrap items-center gap-x-3 font-mono text-xs text-muted-foreground">
          <time dateTime={item.createdAt}>{formatWhen(item.createdAt)}</time>
          {item.savedCount > 0 ? (
            <span className="inline-flex items-center gap-1">
              <Bookmark className="size-3" aria-hidden />
              {item.savedCount} saved
            </span>
          ) : null}
          {item.favouriteCount > 0 ? (
            <span className="inline-flex items-center gap-1 text-primary">
              <Star className="size-3" aria-hidden />
              {item.favouriteCount} starred
            </span>
          ) : null}
        </span>
      </span>
    </Link>
  );
}
