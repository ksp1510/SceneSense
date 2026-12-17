"use client";

import { AlertTriangle, Eye, HelpCircle, Lightbulb, RotateCcw, Sparkles, X } from "lucide-react";
import { useEffect, useRef, type ReactNode } from "react";
import { PhasePlaceholder } from "@/components/common/phase-placeholder";
import { Button } from "@/components/ui/button";
import {
  brightnessLabels,
  challengeLabels,
  confidenceLabels,
  contrastLabels,
  distanceLabels,
  environmentLabels,
  imageIssueLabels,
  lightDirectionLabels,
  lightQualityLabels,
  lightSourceLabels,
  motionLabels,
  sceneCategoryLabels,
  subjectKindLabels,
} from "../labels";
import type { Confidence, SceneAnalysis } from "../schemas";

/**
 * The scene analysis, laid out as readouts (UI-DESIGN-GUIDE §Principles). Every fact the model
 * rated carries its confidence; what it saw, inferred and couldn't tell are kept apart.
 */
export function SceneResults({
  analysis,
  imageUrl,
  onRetake,
  onDone,
}: {
  analysis: SceneAnalysis;
  /** The analysed frame, still in this page's memory. */
  imageUrl: string;
  onRetake: () => void;
  onDone: () => void;
}) {
  const { facts } = analysis;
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
          What the AI sees in your frame. Settings for your camera follow in a later update.
        </p>
      </div>

      {!facts.imageQuality.usable ? (
        <div
          role="alert"
          className="grid gap-1 rounded-xl border border-destructive/40 bg-destructive/10 p-4 text-sm"
        >
          <p className="flex items-center gap-2 font-medium text-destructive">
            <AlertTriangle className="size-4" aria-hidden />
            This frame is hard to analyse
          </p>
          <p>
            {facts.imageQuality.issues.length > 0
              ? `${facts.imageQuality.issues.map((issue) => imageIssueLabels[issue]).join(", ")}. `
              : ""}
            The results below are unreliable. Retake the frame for a better analysis.
          </p>
        </div>
      ) : null}

      <div className="grid grid-cols-[5rem_1fr] items-start gap-3">
        {/* eslint-disable-next-line @next/next/no-img-element -- a blob URL */}
        <img
          src={imageUrl}
          alt="The analysed frame"
          className="aspect-square w-20 rounded-lg bg-black object-cover"
        />
        <div className="grid gap-1">
          <p className="text-xs font-medium tracking-wide text-muted-foreground uppercase">Scene</p>
          <p className="flex flex-wrap items-center gap-2 text-lg font-semibold">
            {sceneCategoryLabels[facts.sceneCategory]}
            <ConfidenceBadge confidence={facts.sceneCategoryConfidence} />
          </p>
          <p className="text-sm text-muted-foreground">{environmentLabels[facts.environment]}</p>
        </div>
      </div>

      <Panel title="Primary subject" confidence={facts.primarySubject.confidence}>
        <p className="text-sm">{facts.primarySubject.description}</p>
        <Readouts
          rows={[
            ["Type", subjectKindLabels[facts.primarySubject.kind]],
            ["Distance", distanceLabels[facts.primarySubject.approximateDistance]],
          ]}
        />
        {facts.secondarySubjects.length > 0 ? (
          <p className="text-sm text-muted-foreground">
            Also in frame: {facts.secondarySubjects.join(" · ")}
          </p>
        ) : null}
      </Panel>

      <Panel title="Lighting" confidence={facts.lighting.confidence}>
        <Readouts
          rows={[
            ["Source", lightSourceLabels[facts.lighting.source]],
            ["Quality", lightQualityLabels[facts.lighting.quality]],
            ["Direction", lightDirectionLabels[facts.lighting.direction]],
            ["Contrast", contrastLabels[facts.lighting.contrast]],
            ["Brightness", brightnessLabels[facts.lighting.apparentBrightness]],
          ]}
        />
        <p className="text-xs text-muted-foreground">
          Brightness is how the frame looks on your phone, which adjusts exposure automatically. It
          is an estimate, not a light measurement.
        </p>
      </Panel>

      <Panel title="Movement" confidence={facts.movement.confidence}>
        <Readouts rows={[["Subject", motionLabels[facts.movement.primarySubject]]]} />
        {facts.movement.description ? (
          <p className="text-sm text-muted-foreground">{facts.movement.description}</p>
        ) : null}
      </Panel>

      {facts.challenges.length > 0 ? (
        <Panel title="Challenges">
          <ul className="flex flex-wrap gap-2" aria-label="Photographic challenges">
            {facts.challenges.map((challenge) => (
              <li
                key={challenge}
                className="rounded-full border border-primary/40 bg-primary/10 px-2.5 py-1 text-xs font-medium text-primary"
              >
                {challengeLabels[challenge]}
              </li>
            ))}
          </ul>
        </Panel>
      ) : null}

      <TextList
        title="Composition"
        icon={<Sparkles className="size-4" aria-hidden />}
        items={facts.compositionSuggestions}
      />
      <TextList
        title="What the AI saw"
        icon={<Eye className="size-4" aria-hidden />}
        items={facts.observations}
      />
      <TextList
        title="What it assumed"
        icon={<Lightbulb className="size-4" aria-hidden />}
        items={facts.assumptions}
      />
      <TextList
        title="What it couldn't tell"
        icon={<HelpCircle className="size-4" aria-hidden />}
        items={facts.uncertainties}
      />

      {analysis.additionalContext ? (
        <p className="text-sm text-muted-foreground">
          Your description: “{analysis.additionalContext}”
        </p>
      ) : null}

      <PhasePlaceholder
        title="Camera settings"
        headingLevel={2}
        phase="Phase 5"
        description="Recommended aperture, shutter speed, ISO, focus and metering for your own camera and lens, calculated from this scene by the photography engine."
      />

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

function ConfidenceBadge({ confidence }: { confidence: Confidence }) {
  const tone =
    confidence === "LOW"
      ? "border-destructive/40 text-destructive"
      : confidence === "MEDIUM"
        ? "border-border text-muted-foreground"
        : "border-primary/40 text-primary";
  return (
    <span
      className={`rounded-full border px-2 py-0.5 text-xs font-medium ${tone}`}
      data-confidence={confidence}
    >
      {confidenceLabels[confidence]}
    </span>
  );
}

function Panel({
  title,
  confidence,
  children,
}: {
  title: string;
  confidence?: Confidence;
  children: ReactNode;
}) {
  const id = `panel-${title.toLowerCase().replace(/\W+/g, "-")}`;
  return (
    <section
      aria-labelledby={id}
      className="grid gap-3 rounded-xl border border-border bg-card p-4"
    >
      <h2 id={id} className="flex items-center justify-between gap-2 text-sm font-medium">
        {title}
        {confidence ? <ConfidenceBadge confidence={confidence} /> : null}
      </h2>
      {children}
    </section>
  );
}

function Readouts({ rows }: { rows: [string, string][] }) {
  return (
    <dl className="grid grid-cols-2 gap-x-4 gap-y-2 sm:grid-cols-3">
      {rows.map(([label, value]) => (
        <div key={label} className="grid gap-0.5">
          <dt className="text-xs text-muted-foreground">{label}</dt>
          <dd className="font-mono text-sm">{value}</dd>
        </div>
      ))}
    </dl>
  );
}

function TextList({ title, icon, items }: { title: string; icon: ReactNode; items: string[] }) {
  if (items.length === 0) {
    return null;
  }
  return (
    <section aria-label={title} className="grid gap-2">
      <h2 className="flex items-center gap-2 text-sm font-medium text-muted-foreground">
        {icon}
        {title}
      </h2>
      <ul className="grid list-disc gap-1 pl-5 text-sm">
        {items.map((item) => (
          <li key={item}>{item}</li>
        ))}
      </ul>
    </section>
  );
}
