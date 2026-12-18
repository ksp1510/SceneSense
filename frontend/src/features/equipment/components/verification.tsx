import { ExternalLink, ShieldAlert, ShieldCheck } from "lucide-react";
import type { CatalogueSource, PartSource } from "../schemas";

/**
 * Whether a catalogue entry's values were checked against the manufacturer's documents
 * (PHASE-4-PLAN D4). Unverified entries are shown only where the server offers them.
 */
export function VerificationBadge({ status }: { status: "VERIFIED" | "UNVERIFIED" }) {
  return status === "VERIFIED" ? (
    <span className="inline-flex items-center gap-1 rounded-full bg-primary/15 px-2 py-0.5 text-xs text-primary">
      <ShieldCheck className="size-3" aria-hidden />
      Verified
    </span>
  ) : (
    <span className="inline-flex items-center gap-1 rounded-full bg-destructive/15 px-2 py-0.5 text-xs text-destructive">
      <ShieldAlert className="size-3" aria-hidden />
      Unverified
    </span>
  );
}

export const partSourceLabels: Record<PartSource, string> = {
  MANUFACTURER_VERIFIED: "Verified specification",
  MANUFACTURER_UNVERIFIED: "Unverified specification",
  USER_INPUT: "Your own values",
};

/** Where a catalogue entry's values come from. */
export function SourceLinks({ sources }: { sources: CatalogueSource[] }) {
  if (sources.length === 0) {
    return null;
  }
  return (
    <ul className="grid gap-1 text-xs" aria-label="Sources">
      {sources.map((s) => (
        <li key={s.key}>
          <a
            href={s.url}
            target="_blank"
            rel="noreferrer noopener"
            className="inline-flex items-center gap-1 text-primary underline-offset-4 hover:underline"
          >
            {s.title}
            <ExternalLink className="size-3" aria-hidden />
          </a>
        </li>
      ))}
    </ul>
  );
}
