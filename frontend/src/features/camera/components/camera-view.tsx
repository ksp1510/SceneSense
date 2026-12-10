"use client";

import { cn } from "cn";
import { Flashlight, FlashlightOff, Grid3x3, SwitchCamera, X } from "lucide-react";
import { useEffect, useRef, type ReactNode } from "react";
import { CameraPreview } from "./camera-preview";

/**
 * The full-screen live camera: preview, camera-on indicator and controls. It covers the tab bar
 * while open (UI-DESIGN-GUIDE, Layout).
 */
export function CameraView({
  stream,
  mirrored,
  onVideo,
  showGrid,
  onToggleGrid,
  canSwitch,
  onSwitch,
  torchSupported,
  torchOn,
  onToggleTorch,
  capturing,
  captureError,
  onCapture,
  onClose,
}: {
  /** Null while the camera is restarting, for example when switching cameras. */
  stream: MediaStream | null;
  mirrored: boolean;
  onVideo: (video: HTMLVideoElement | null) => void;
  showGrid: boolean;
  onToggleGrid: () => void;
  canSwitch: boolean;
  onSwitch: () => void;
  torchSupported: boolean;
  torchOn: boolean;
  onToggleTorch: () => void;
  capturing: boolean;
  captureError: string | null;
  onCapture: () => void;
  onClose: () => void;
}) {
  const captureButton = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    captureButton.current?.focus();
  }, []);

  useEffect(() => {
    const onKey = (event: KeyboardEvent) => {
      if (event.key === "Escape") {
        onClose();
      }
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [onClose]);

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label="Camera"
      className="fixed inset-0 z-50 flex flex-col bg-black text-white"
    >
      <div className="flex items-center justify-between px-3 pt-[max(0.75rem,env(safe-area-inset-top))] pb-3">
        <RoundButton label="Close camera" onClick={onClose}>
          <X className="size-6" aria-hidden />
        </RoundButton>
        <p
          className="flex items-center gap-2 rounded-full bg-black/60 px-3 py-1.5 text-xs font-medium"
          role="status"
        >
          <span className="size-2 rounded-full bg-red-500 motion-safe:animate-pulse" aria-hidden />
          Camera on
        </p>
        <RoundButton
          label={showGrid ? "Hide composition grid" : "Show composition grid"}
          pressed={showGrid}
          onClick={onToggleGrid}
        >
          <Grid3x3 className="size-6" aria-hidden />
        </RoundButton>
      </div>

      <div className="relative min-h-0 flex-1">
        {stream ? (
          <CameraPreview
            stream={stream}
            mirrored={mirrored}
            showGrid={showGrid}
            onVideo={onVideo}
          />
        ) : (
          <p role="status" className="flex size-full items-center justify-center text-sm">
            Starting camera…
          </p>
        )}
        {captureError ? (
          <p
            role="alert"
            className="absolute inset-x-4 bottom-4 rounded-lg bg-black/80 px-4 py-3 text-center text-sm"
          >
            {captureError}
          </p>
        ) : null}
      </div>

      <div className="grid grid-cols-3 items-center px-6 pt-4 pb-[max(1.5rem,env(safe-area-inset-bottom))]">
        <div className="justify-self-start">
          {torchSupported ? (
            <RoundButton
              label={torchOn ? "Turn flashlight off" : "Turn flashlight on"}
              pressed={torchOn}
              onClick={onToggleTorch}
            >
              {torchOn ? (
                <Flashlight className="size-6" aria-hidden />
              ) : (
                <FlashlightOff className="size-6" aria-hidden />
              )}
            </RoundButton>
          ) : null}
        </div>
        <button
          ref={captureButton}
          type="button"
          onClick={onCapture}
          disabled={capturing || !stream}
          aria-label="Capture frame"
          className="size-18 justify-self-center rounded-full border-4 border-white p-1 outline-none focus-visible:ring-4 focus-visible:ring-primary disabled:opacity-60"
        >
          <span
            className={cn(
              "block size-full rounded-full bg-white transition-transform",
              capturing && "scale-90",
            )}
          />
        </button>
        <div className="justify-self-end">
          {canSwitch ? (
            <RoundButton label="Switch camera" onClick={onSwitch}>
              <SwitchCamera className="size-6" aria-hidden />
            </RoundButton>
          ) : null}
        </div>
      </div>
    </div>
  );
}

function RoundButton({
  label,
  pressed,
  onClick,
  children,
}: {
  label: string;
  pressed?: boolean;
  onClick: () => void;
  children: ReactNode;
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      aria-label={label}
      aria-pressed={pressed}
      className={cn(
        "flex size-12 items-center justify-center rounded-full bg-black/60 outline-none focus-visible:ring-4 focus-visible:ring-primary",
        pressed && "text-primary",
      )}
    >
      {children}
    </button>
  );
}
