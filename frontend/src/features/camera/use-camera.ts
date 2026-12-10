"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { cameraAvailability, classifyCameraError, type CameraError } from "./camera-errors";
import {
  applyTorch,
  countVideoInputs,
  describeTrack,
  openCameraStream,
  queryCameraPermission,
  stopStream,
  videoTrack,
  type CameraPermission,
  type Facing,
} from "./media";

/**
 * - idle: no stream; the camera has not been started, or was closed.
 * - starting: waiting for the browser (and possibly the permission prompt).
 * - live: a stream is open and the indicator is on.
 * - paused: the page was hidden, so the stream was stopped; the user resumes it.
 * - error: the camera could not start or stopped unexpectedly.
 */
export type CameraStatus = "idle" | "starting" | "live" | "paused" | "error";

export interface CameraState {
  status: CameraStatus;
  /** True while "starting" replaces a camera that was already live (switching cameras). */
  restarting: boolean;
  stream: MediaStream | null;
  error: CameraError | null;
  /** The facing direction the browser reports, if it reports one. */
  facing: Facing | undefined;
  canSwitch: boolean;
  torchSupported: boolean;
  torchOn: boolean;
  permission: CameraPermission;
}

const INITIAL: CameraState = {
  status: "idle",
  restarting: false,
  stream: null,
  error: null,
  facing: undefined,
  canSwitch: false,
  torchSupported: false,
  torchOn: false,
  permission: "unknown",
};

/**
 * Owns the phone camera's MediaStream (TDD §12, "Camera Hook Responsibilities"). The camera is
 * opened only by start(), never on mount, and every track is stopped on stop(), on unmount and
 * when the page is hidden, so nothing records in the background.
 */
export function useCamera() {
  const [state, setState] = useState<CameraState>(INITIAL);
  const streamRef = useRef<MediaStream | null>(null);
  const requestedFacing = useRef<Facing>("environment");
  // Incremented by every start/stop; a getUserMedia result from an older request is discarded.
  const generation = useRef(0);

  const release = useCallback(() => {
    generation.current += 1;
    const stream = streamRef.current;
    streamRef.current = null;
    stopStream(stream);
  }, []);

  const open = useCallback(
    async (facing: Facing) => {
      const restarting = streamRef.current !== null;
      release();
      const unavailable = cameraAvailability();
      if (unavailable) {
        setState((s) => ({ ...s, status: "error", stream: null, error: unavailable }));
        return;
      }
      const request = generation.current;
      requestedFacing.current = facing;
      setState((s) => ({ ...s, status: "starting", restarting, error: null, torchOn: false }));

      let stream: MediaStream;
      try {
        stream = await openCameraStream(facing);
      } catch (error) {
        if (request !== generation.current) {
          return;
        }
        const classified = classifyCameraError(error);
        setState((s) => ({
          ...s,
          status: "error",
          stream: null,
          error: classified,
          permission: classified.kind === "permission-denied" ? "denied" : s.permission,
        }));
        return;
      }
      if (request !== generation.current) {
        // Stopped or restarted while the browser was opening the camera.
        stopStream(stream);
        return;
      }
      streamRef.current = stream;

      const track = videoTrack(stream);
      const info = track ? describeTrack(track) : undefined;
      track?.addEventListener("ended", () => {
        if (streamRef.current !== stream) {
          return;
        }
        release();
        setState((s) => ({
          ...s,
          status: "error",
          stream: null,
          error: { kind: "interrupted" },
          torchOn: false,
        }));
      });

      setState((s) => ({
        ...s,
        status: "live",
        stream,
        error: null,
        facing: info?.facing,
        torchSupported: info?.torchSupported ?? false,
        torchOn: false,
        permission: "granted",
      }));

      const cameras = await countVideoInputs().catch(() => 0);
      if (request === generation.current) {
        setState((s) => ({ ...s, canSwitch: cameras > 1 }));
      }
    },
    [release],
  );

  /** Opens the camera, preferring the rear camera. May show the browser's permission prompt. */
  const start = useCallback(() => open(requestedFacing.current), [open]);

  /** Stops every track and turns the camera indicator off. */
  const stop = useCallback(() => {
    release();
    setState((s) => ({ ...s, status: "idle", stream: null, error: null, torchOn: false }));
  }, [release]);

  /** Switches between rear and front cameras. The old stream is stopped first, because many
   * phones can't open two cameras at once. */
  const switchCamera = useCallback(() => {
    const current = state.facing ?? requestedFacing.current;
    return open(current === "environment" ? "user" : "environment");
  }, [open, state.facing]);

  const setTorch = useCallback(async (on: boolean) => {
    const track = streamRef.current ? videoTrack(streamRef.current) : undefined;
    if (!track) {
      return;
    }
    try {
      await applyTorch(track, on);
      setState((s) => ({ ...s, torchOn: on }));
    } catch {
      // The device refused (for example, the torch is in use by another app). Report it as
      // unavailable rather than leave a control that does nothing.
      setState((s) => ({ ...s, torchOn: false, torchSupported: false }));
    }
  }, []);

  // Read the permission without prompting, so the screen can explain a blocked camera up front.
  useEffect(() => {
    let active = true;
    void queryCameraPermission().then((permission) => {
      if (active) {
        setState((s) => (s.permission === "unknown" ? { ...s, permission } : s));
      }
    });
    return () => {
      active = false;
    };
  }, []);

  // Never keep the camera running while the page is hidden (tab switch, app switch, lock).
  useEffect(() => {
    const onVisibility = () => {
      if (document.visibilityState === "hidden" && streamRef.current) {
        release();
        setState((s) => ({ ...s, status: "paused", stream: null, torchOn: false }));
      }
    };
    document.addEventListener("visibilitychange", onVisibility);
    return () => document.removeEventListener("visibilitychange", onVisibility);
  }, [release]);

  // Leaving the analyzer stops the camera.
  useEffect(() => release, [release]);

  return { ...state, start, stop, switchCamera, setTorch };
}

export type UseCameraResult = ReturnType<typeof useCamera>;
