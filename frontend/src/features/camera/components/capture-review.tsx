"use client";

import { Construction, RotateCcw, Trash2 } from "lucide-react";
import { Button } from "@/components/ui/button";
import { formatBytes, type CapturedFrame } from "../capture";

/**
 * The captured frame, held only in this page's memory. Scene analysis (Phase 3) will start from
 * here; until then the screen says so instead of offering an action that does nothing.
 */
export function CaptureReview({
  frame,
  imageUrl,
  onRetake,
  onDiscard,
}: {
  frame: CapturedFrame;
  /** A blob URL for frame.blob, owned (and revoked) by the caller. */
  imageUrl: string;
  onRetake: () => void;
  onDiscard: () => void;
}) {
  return (
    <section aria-labelledby="capture-title" className="grid gap-4">
      <h1 id="capture-title" className="text-2xl font-semibold tracking-tight">
        Captured frame
      </h1>
      {/* A blob URL; next/image can't optimise it and shouldn't. */}
      {/* eslint-disable-next-line @next/next/no-img-element */}
      <img
        src={imageUrl}
        alt="The frame you captured"
        width={frame.width}
        height={frame.height}
        className="max-h-[60dvh] w-full rounded-xl bg-black object-contain"
      />
      <p className="font-mono text-xs text-muted-foreground" data-testid="capture-details">
        {frame.width} × {frame.height} · {formatBytes(frame.blob.size)} · JPEG
      </p>

      <div className="grid gap-2 rounded-xl border border-dashed border-border bg-card p-4">
        <p className="flex items-center gap-2 text-sm font-medium text-primary">
          <Construction className="size-4" aria-hidden />
          Scene analysis · Phase 3
        </p>
        <p className="text-sm text-muted-foreground">
          Analysing this frame arrives in Phase 3. The frame stays on this device and is discarded
          when you retake, discard or leave this screen.
        </p>
      </div>

      <div className="flex gap-3">
        <Button className="h-11 flex-1" onClick={onRetake}>
          <RotateCcw aria-hidden />
          Retake
        </Button>
        <Button variant="outline" className="h-11 flex-1" onClick={onDiscard}>
          <Trash2 aria-hidden />
          Discard
        </Button>
      </div>
    </section>
  );
}
