/**
 * Why the camera could not start or stopped working. Each kind maps to one message and one
 * recovery action in the UI; browsers report these as DOMException names that vary slightly.
 */
export type CameraErrorKind =
  | "insecure-context"
  | "unsupported"
  | "permission-denied"
  | "not-found"
  | "in-use"
  | "interrupted"
  | "unknown";

export interface CameraError {
  kind: CameraErrorKind;
  /** The browser's own error name, kept for diagnostics only. Never shown as the message. */
  cause?: string;
}

/** Classifies a getUserMedia rejection. */
export function classifyCameraError(error: unknown): CameraError {
  const name = error instanceof Error || error instanceof DOMException ? error.name : undefined;
  switch (name) {
    case "NotAllowedError":
    case "PermissionDeniedError":
      return { kind: "permission-denied", cause: name };
    // Thrown by a Permissions-Policy or a document that is not allowed to use the camera.
    case "SecurityError":
      return { kind: "insecure-context", cause: name };
    case "NotFoundError":
    case "DevicesNotFoundError":
    case "OverconstrainedError":
      return { kind: "not-found", cause: name };
    case "NotReadableError":
    case "TrackStartError":
    case "AbortError":
      return { kind: "in-use", cause: name };
    case "TypeError":
      return { kind: "unsupported", cause: name };
    default:
      return { kind: "unknown", cause: name };
  }
}

/**
 * Checks, before any request, whether this page can use the camera at all. getUserMedia exists
 * only in secure contexts (HTTPS or localhost), so on plain HTTP over a LAN it is simply absent.
 */
export function cameraAvailability(): CameraError | null {
  if (typeof window === "undefined") {
    return { kind: "unsupported" };
  }
  if (!window.isSecureContext) {
    return { kind: "insecure-context" };
  }
  if (typeof navigator.mediaDevices?.getUserMedia !== "function") {
    return { kind: "unsupported" };
  }
  return null;
}

export interface CameraErrorCopy {
  title: string;
  description: string;
  /** Whether trying again can help without the user changing anything outside the page. */
  retryable: boolean;
}

export function cameraErrorCopy(kind: CameraErrorKind): CameraErrorCopy {
  switch (kind) {
    case "insecure-context":
      return {
        title: "Camera needs a secure connection",
        description:
          "Browsers only allow camera access over HTTPS. Open SceneSense from its https:// address.",
        retryable: false,
      };
    case "unsupported":
      return {
        title: "This browser can't use the camera",
        description:
          "Open SceneSense in a current version of Chrome, Safari, Firefox or Edge on your phone.",
        retryable: false,
      };
    case "permission-denied":
      return {
        title: "Camera access is blocked",
        description:
          "Allow camera access for this site in your browser's site settings, then try again. On iPhone: Settings › Safari › Camera. On Android Chrome: the icon left of the address › Permissions.",
        retryable: true,
      };
    case "not-found":
      return {
        title: "No camera found",
        description: "This device doesn't report a camera SceneSense can use.",
        retryable: true,
      };
    case "in-use":
      return {
        title: "The camera is busy",
        description:
          "Another app or browser tab may be using the camera. Close it, then try again.",
        retryable: true,
      };
    case "interrupted":
      return {
        title: "The camera stopped",
        description:
          "The camera was disconnected or taken by another app. Start it again to continue.",
        retryable: true,
      };
    case "unknown":
      return {
        title: "The camera couldn't start",
        description: "Something unexpected went wrong. Try again.",
        retryable: true,
      };
  }
}
