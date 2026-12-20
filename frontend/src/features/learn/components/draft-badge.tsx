import type { GuideStatus } from "../schemas";

/** Marks a guide the owner hasn't reviewed yet (PHASE-6-PLAN K3). Nothing for reviewed guides. */
export function DraftBadge({ status }: { status: GuideStatus }) {
  if (status !== "DRAFT") {
    return null;
  }
  return (
    <span className="rounded-full border border-border px-2 py-0.5 text-xs whitespace-nowrap text-muted-foreground">
      Not yet reviewed
    </span>
  );
}
