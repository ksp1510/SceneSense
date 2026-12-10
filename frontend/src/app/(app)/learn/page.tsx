import type { Metadata } from "next";
import { PhasePlaceholder } from "@/components/common/phase-placeholder";

export const metadata: Metadata = { title: "Learn" };

export default function LearnPage() {
  return (
    <PhasePlaceholder
      title="Learning Centre"
      phase="Phase 6"
      description="Searchable photography guides, from the exposure triangle to night photography, linked to your recommendations."
    />
  );
}
