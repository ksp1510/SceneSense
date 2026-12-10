"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { CaptureError, captureFrame, type CapturedFrame } from "./capture";
import { CameraStart } from "./components/camera-start";
import { CameraView } from "./components/camera-view";
import { CaptureReview } from "./components/capture-review";
import { useCamera } from "./use-camera";

/**
 * The Scene Analyzer screen (PRD §B, FR-01): start the camera, frame the scene, capture one still,
 * review it. Stream handling lives in useCamera and frame processing in capture.ts; this component
 * only decides which of the three views to show.
 */
export function SceneAnalyzer() {
  const camera = useCamera();
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const [showGrid, setShowGrid] = useState(true);
  const [review, setReview] = useState<{ frame: CapturedFrame; url: string } | null>(null);
  const reviewRef = useRef(review);
  const [capturing, setCapturing] = useState(false);
  const [captureError, setCaptureError] = useState<string | null>(null);

  const { status, start, stop } = camera;

  // The review image's blob URL is created on capture and revoked whenever the frame is dropped:
  // on retake, discard, and when leaving the screen. Nothing else holds the frame.
  const showReview = useCallback((next: { frame: CapturedFrame; url: string } | null) => {
    if (reviewRef.current) {
      URL.revokeObjectURL(reviewRef.current.url);
    }
    reviewRef.current = next;
    setReview(next);
  }, []);

  useEffect(
    () => () => {
      if (reviewRef.current) {
        URL.revokeObjectURL(reviewRef.current.url);
        reviewRef.current = null;
      }
    },
    [],
  );

  const onVideo = useCallback((video: HTMLVideoElement | null) => {
    videoRef.current = video;
  }, []);

  const startCamera = useCallback(() => {
    showReview(null);
    setCaptureError(null);
    void start();
  }, [start, showReview]);

  const closeCamera = useCallback(() => {
    setCaptureError(null);
    stop();
  }, [stop]);

  const capture = useCallback(async () => {
    const video = videoRef.current;
    if (!video || capturing) {
      return;
    }
    setCapturing(true);
    setCaptureError(null);
    try {
      const captured = await captureFrame(video);
      showReview({ frame: captured, url: URL.createObjectURL(captured.blob) });
      // The frame is all that's needed; turn the camera off rather than keep it running.
      stop();
    } catch (error) {
      setCaptureError(
        error instanceof CaptureError
          ? error.message
          : "The frame couldn't be captured. Try again.",
      );
    } finally {
      setCapturing(false);
    }
  }, [capturing, stop, showReview]);

  // Full screen while live, and while switching cameras so the view doesn't flash closed. A
  // first start stays on the start panel, which shows progress during the permission prompt.
  const showView = status === "live" || (status === "starting" && camera.restarting);

  return (
    <>
      {review ? (
        <CaptureReview
          frame={review.frame}
          imageUrl={review.url}
          onRetake={startCamera}
          onDiscard={() => showReview(null)}
        />
      ) : (
        <section aria-labelledby="analyzer-title" className="grid gap-4">
          <h1 id="analyzer-title" className="text-2xl font-semibold tracking-tight">
            Scene Analyzer
          </h1>
          <CameraStart
            status={status}
            error={camera.error}
            permissionDenied={camera.permission === "denied"}
            onStart={startCamera}
          />
        </section>
      )}

      {showView ? (
        <CameraView
          stream={camera.stream}
          mirrored={camera.facing === "user"}
          onVideo={onVideo}
          showGrid={showGrid}
          onToggleGrid={() => setShowGrid((on) => !on)}
          canSwitch={camera.canSwitch}
          onSwitch={() => void camera.switchCamera()}
          torchSupported={camera.torchSupported}
          torchOn={camera.torchOn}
          onToggleTorch={() => void camera.setTorch(!camera.torchOn)}
          capturing={capturing}
          captureError={captureError}
          onCapture={() => void capture()}
          onClose={closeCamera}
        />
      ) : null}
    </>
  );
}
