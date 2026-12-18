"use client";

import { RotateCcw, X } from "lucide-react";
import { useEffect, useRef } from "react";
import { Button } from "@/components/ui/button";
import { HistoryNotice } from "@/features/history/components/history-notice";
import { RecommendationPanel } from "@/features/recommendations/components/recommendation-panel";
import type { SceneAnalysis } from "../schemas";
import { FrameImage, SceneFactsView } from "./scene-facts-view";

/**
 * The scene analysis, laid out as readouts (UI-DESIGN-GUIDE §Principles). Every fact the model
 * rated carries its confidence; what it saw, inferred and couldn't tell are kept apart.
 */
export function SceneResults({
  analysis,
  imageUrl,
  thumbnailFailed = false,
  onRetake,
  onDone,
}: {
  analysis: SceneAnalysis;
  /** The analysed frame, still in this page's memory. */
  imageUrl: string;
  /** The user asked to keep a thumbnail but this browser couldn't make one. */
  thumbnailFailed?: boolean;
  onRetake: () => void;
  /** Leaves the results; also called once the analysis is deleted from history. */
  onDone: () => void;
}) {
  const heading = useRef<HTMLHeadingElement>(null);

  useEffect(() => {
    heading.current?.focus();
  }, []);

  return (
    <section aria-labelledby="results-title" className="grid gap-5">
      <div className="grid gap-1">
        <h1
          id="results-title"
          ref={heading}
          tabIndex={-1}
          className="text-2xl font-semibold tracking-tight outline-none"
        >
          Scene analysis
        </h1>
        <p className="text-sm text-muted-foreground">
          What the AI sees in your frame, then settings for your own camera.
        </p>
      </div>

      <HistoryNotice
        analysisId={analysis.id}
        hasThumbnail={analysis.hasThumbnail}
        thumbnailFailed={thumbnailFailed}
        onDeleted={onDone}
      />

      <SceneFactsView analysis={analysis} image={<FrameImage url={imageUrl} />} />

      <RecommendationPanel sceneAnalysisId={analysis.id} />

      <div className="flex gap-3">
        <Button className="h-11 flex-1" onClick={onRetake}>
          <RotateCcw aria-hidden />
          New frame
        </Button>
        <Button variant="outline" className="h-11 flex-1" onClick={onDone}>
          <X aria-hidden />
          Done
        </Button>
      </div>
    </section>
  );
}
