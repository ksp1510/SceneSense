"use client";

import { cn } from "cn";
import { useCallback, useState } from "react";
import { CompositionGrid } from "./composition-grid";

/**
 * Shows the live stream at its true aspect ratio, as large as fits, so the preview and the grid
 * show exactly what a capture will contain (nothing is cropped).
 */
export function CameraPreview({
  stream,
  mirrored,
  showGrid,
  onVideo,
}: {
  stream: MediaStream;
  mirrored: boolean;
  showGrid: boolean;
  /** Receives the video element while it shows this stream, and null when it stops. */
  onVideo: (video: HTMLVideoElement | null) => void;
}) {
  const [ratio, setRatio] = useState<number | null>(null);

  const attach = useCallback(
    (video: HTMLVideoElement | null) => {
      if (!video) {
        return;
      }
      video.srcObject = stream;
      // Autoplay is allowed for muted inline video; play() can still reject if interrupted.
      video.play().catch(() => undefined);
      onVideo(video);
      return () => {
        onVideo(null);
        video.srcObject = null;
      };
    },
    [stream, onVideo],
  );

  const updateRatio = (element: HTMLVideoElement) => {
    if (element.videoWidth > 0 && element.videoHeight > 0) {
      setRatio(element.videoWidth / element.videoHeight);
    }
  };

  return (
    <div className="[container-type:size] flex size-full items-center justify-center">
      <div
        className="relative overflow-hidden bg-black"
        style={
          ratio
            ? {
                aspectRatio: ratio,
                width: `min(100cqw, calc(100cqh * ${ratio}))`,
              }
            : { width: "100%", height: "100%" }
        }
      >
        <video
          ref={attach}
          data-testid="camera-video"
          className={cn("size-full object-contain", mirrored && "-scale-x-100")}
          autoPlay
          muted
          playsInline
          disablePictureInPicture
          onLoadedMetadata={(event) => updateRatio(event.currentTarget)}
          onResize={(event) => updateRatio(event.currentTarget)}
          aria-label="Live camera preview"
        />
        {showGrid ? <CompositionGrid /> : null}
      </div>
    </div>
  );
}
