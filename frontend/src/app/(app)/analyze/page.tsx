import type { Metadata } from "next";
import { PhasePlaceholder } from "@/components/common/phase-placeholder";

export const metadata: Metadata = { title: "Analyze" };

export default function AnalyzePage() {
  return (
    <PhasePlaceholder
      title="Scene Analyzer"
      phase="Phase 2"
      description="Camera preview and still-frame capture arrive in Phase 2. AI scene analysis follows in Phase 3, and settings recommendations in Phase 5."
    />
  );
}
