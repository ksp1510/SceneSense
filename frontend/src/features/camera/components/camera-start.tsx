"use client";

import { Camera, CameraOff, Loader2 } from "lucide-react";
import { Button } from "@/components/ui/button";
import { cameraErrorCopy, type CameraError } from "../camera-errors";
import type { CameraStatus } from "../use-camera";

/**
 * What the analyzer shows while the camera is off: an explanation and a start button, a paused
 * notice, or an error with what to do about it. The browser's permission prompt appears only
 * after the user taps the button.
 */
export function CameraStart({
  status,
  error,
  permissionDenied,
  onStart,
}: {
  status: CameraStatus;
  error: CameraError | null;
  permissionDenied: boolean;
  onStart: () => void;
}) {
  const starting = status === "starting";

  if (status === "error" && error) {
    const copy = cameraErrorCopy(error.kind);
    return (
      <Panel icon={<CameraOff className="size-8 text-destructive" aria-hidden />}>
        <div role="alert" className="grid gap-1">
          <h2 className="font-medium">{copy.title}</h2>
          <p className="text-sm text-muted-foreground">{copy.description}</p>
        </div>
        {copy.retryable ? (
          <Button className="h-11 px-5" onClick={onStart}>
            Try again
          </Button>
        ) : null}
      </Panel>
    );
  }

  const paused = status === "paused";
  return (
    <Panel icon={<Camera className="size-8 text-primary" aria-hidden />}>
      <div className="grid gap-1">
        <h2 className="font-medium">
          {paused ? "Camera paused" : "Point your phone at the scene"}
        </h2>
        <p className="text-sm text-muted-foreground">
          {paused
            ? "The camera stopped when you left the page. Start it again to continue."
            : "Your phone's camera only observes the scene. You'll apply settings on your own camera. Nothing is uploaded or recorded: you capture a single frame, and it stays on this device."}
        </p>
        {permissionDenied ? (
          <p className="text-sm text-muted-foreground">
            {cameraErrorCopy("permission-denied").description}
          </p>
        ) : null}
      </div>
      <Button className="h-11 px-5" onClick={onStart} disabled={starting}>
        {starting ? (
          <Loader2 className="motion-safe:animate-spin" aria-hidden />
        ) : (
          <Camera aria-hidden />
        )}
        {starting ? "Starting camera…" : paused ? "Resume camera" : "Start camera"}
      </Button>
    </Panel>
  );
}

function Panel({ icon, children }: { icon: React.ReactNode; children: React.ReactNode }) {
  return (
    <div className="grid justify-items-center gap-4 rounded-xl border border-border bg-card p-6 text-center">
      {icon}
      {children}
    </div>
  );
}
