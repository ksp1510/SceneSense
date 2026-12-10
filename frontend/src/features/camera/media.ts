/**
 * Thin wrappers over the MediaDevices API. Browsers differ in which camera controls they expose
 * (TDD §12), so every optional capability is detected, never assumed.
 */

export type Facing = "environment" | "user";

/** What the browser reports about the active camera. */
export interface TrackInfo {
  /** Undefined when the browser doesn't say (common for desktop webcams). */
  facing: Facing | undefined;
  torchSupported: boolean;
  width: number | undefined;
  height: number | undefined;
}

// `torch` is a non-standard (Image Capture) constraint. Chrome on Android supports it; others
// mostly don't. TypeScript's DOM types leave it out.
interface TorchCapabilities extends MediaTrackCapabilities {
  torch?: boolean;
}
interface TorchConstraintSet extends MediaTrackConstraintSet {
  torch?: boolean;
}

export function videoConstraints(facing: Facing): MediaStreamConstraints {
  return {
    audio: false,
    video: {
      facingMode: { ideal: facing },
      width: { ideal: 1920 },
      height: { ideal: 1080 },
    },
  };
}

export function openCameraStream(facing: Facing): Promise<MediaStream> {
  return navigator.mediaDevices.getUserMedia(videoConstraints(facing));
}

export function stopStream(stream: MediaStream | null | undefined): void {
  stream?.getTracks().forEach((track) => track.stop());
}

export function videoTrack(stream: MediaStream): MediaStreamTrack | undefined {
  return stream.getVideoTracks()[0];
}

export function describeTrack(track: MediaStreamTrack): TrackInfo {
  const settings = track.getSettings();
  const capabilities: TorchCapabilities =
    typeof track.getCapabilities === "function" ? track.getCapabilities() : {};
  const facing =
    settings.facingMode === "environment" || settings.facingMode === "user"
      ? settings.facingMode
      : undefined;
  return {
    facing,
    torchSupported: capabilities.torch === true,
    width: settings.width,
    height: settings.height,
  };
}

export async function applyTorch(track: MediaStreamTrack, on: boolean): Promise<void> {
  const constraint: TorchConstraintSet = { torch: on };
  await track.applyConstraints({ advanced: [constraint] });
}

/**
 * Counts cameras. Browsers hide device details until permission is granted, so call it after a
 * stream has opened.
 */
export async function countVideoInputs(): Promise<number> {
  if (typeof navigator.mediaDevices?.enumerateDevices !== "function") {
    return 0;
  }
  const devices = await navigator.mediaDevices.enumerateDevices();
  return devices.filter((device) => device.kind === "videoinput").length;
}

export type CameraPermission = PermissionState | "unknown";

/**
 * Reads the camera permission without prompting. Not every browser supports the "camera"
 * permission name; those report "unknown" and the user simply taps to start.
 */
export async function queryCameraPermission(): Promise<CameraPermission> {
  try {
    const status = await navigator.permissions?.query({ name: "camera" as PermissionName });
    return status?.state ?? "unknown";
  } catch {
    return "unknown";
  }
}
