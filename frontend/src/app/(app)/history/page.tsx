import type { Metadata } from "next";
import { PhasePlaceholder } from "@/components/common/phase-placeholder";

export const metadata: Metadata = { title: "History" };

export default function HistoryPage() {
  return (
    <PhasePlaceholder
      title="History"
      phase="Phase 7"
      description="Your saved scene analyses, with notes, favourites, feedback and deletion controls."
    />
  );
}
