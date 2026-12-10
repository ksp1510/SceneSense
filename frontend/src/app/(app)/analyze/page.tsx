import type { Metadata } from "next";
import { SceneAnalyzer } from "@/features/camera/scene-analyzer";

export const metadata: Metadata = { title: "Analyze" };

export default function AnalyzePage() {
  return <SceneAnalyzer />;
}
