import Link from "next/link";
import { guideHref, type SearchHit } from "../schemas";
import { DraftBadge } from "./draft-badge";

/** Passages with their guide, section and source. */
export function PassageList({ label, items }: { label: string; items: SearchHit[] }) {
  return (
    <ul className="grid gap-3" aria-label={label}>
      {items.map((hit) => (
        <li key={`${hit.guideSlug}#${hit.anchor}`}>
          <Link
            href={guideHref(hit.guideSlug, hit.anchor)}
            className="grid gap-1 rounded-xl border border-border bg-card p-4 hover:border-primary/60"
          >
            <span className="flex flex-wrap items-baseline justify-between gap-2">
              <span className="font-medium">{hit.heading}</span>
              <DraftBadge status={hit.status} />
            </span>
            <span className="text-sm text-muted-foreground">{hit.excerpt}</span>
            <span className="text-xs text-muted-foreground">
              {hit.guideTitle} · {hit.source.title}
            </span>
          </Link>
        </li>
      ))}
    </ul>
  );
}
