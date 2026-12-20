"use client";

import { useId } from "react";
import { useRelatedReading } from "../hooks";
import { PassageList } from "./search-results";

/**
 * Up to three guide sections for this scene and intent. Extra reading, so it stays out of the way:
 * nothing while loading, and nothing if it can't be loaded.
 */
export function RelatedReading({
  sceneAnalysisId,
  intent,
}: {
  sceneAnalysisId: string;
  intent: string;
}) {
  const related = useRelatedReading(sceneAnalysisId, intent);
  const titleId = useId();
  if (!related.data || related.data.items.length === 0) {
    return null;
  }
  return (
    <section aria-labelledby={titleId} className="grid gap-3">
      <h2 id={titleId} className="text-lg font-medium">
        Related reading
      </h2>
      <PassageList label="Guide sections for this scene" items={related.data.items} />
    </section>
  );
}
