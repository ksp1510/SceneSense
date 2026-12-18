"use client";

import { RotateCcw, Trash2 } from "lucide-react";
import type { ReactNode } from "react";
import { Button } from "@/components/ui/button";
import { formatBytes, type CapturedFrame } from "../capture";

/**
 * The captured frame, held only in this page's memory, with whatever comes next (the analysis
 * form, its progress or an error) passed in as children. Retake and Discard are always available.
 */
export function CaptureReview({
  frame,
  imageUrl,
  onRetake,
  onDiscard,
  children,
}: {
  frame: CapturedFrame;
  /** A blob URL for frame.blob, owned (and revoked) by the caller. */
  imageUrl: string;
  onRetake: () => void;
  onDiscard: () => void;
  children?: ReactNode;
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
        className="max-h-[50dvh] w-full rounded-xl bg-black object-contain"
      />
      <p className="font-mono text-xs text-muted-foreground" data-testid="capture-details">
        {frame.width} × {frame.height} · {formatBytes(frame.blob.size)} · JPEG
      </p>

      {children}

      <p className="text-xs text-muted-foreground">
        To analyse it, the frame is sent to SceneSense and its AI provider. Neither stores it, and
        it leaves this device only when you tap Analyze. Retake, Discard or leaving this screen
        drops it. The analysis (what the AI saw, in words) is kept in your history until you delete
        it.
      </p>

      <div className="flex gap-3">
        <Button variant="outline" className="h-11 flex-1" onClick={onRetake}>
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
