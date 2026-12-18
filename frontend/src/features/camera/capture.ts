/**
 * Still-frame capture: draw the current video frame to a canvas, scale it down to the analysis
 * size and encode it as JPEG (TDD §5, steps 1–2; decisions in docs/PHASE-2-PLAN.md).
 *
 * - Orientation: browsers deliver video frames upright, and videoWidth/videoHeight already
 *   reflect the device's rotation, so the canvas copy is upright without EXIF tricks.
 * - Metadata: a canvas re-encode carries no EXIF, so no GPS or device data leaves the phone.
 * - Mirroring: the front-camera preview is mirrored for comfort, but the captured frame never
 *   is; it records the scene as it is.
 */

export const CAPTURE_CONFIG = {
  /**
   * Longest edge, in pixels, of the frame sent for analysis. OpenAI's high-detail vision input
   * scales images so the short side is at most 768 px; 1536 px on the long edge keeps that for
   * every aspect ratio from 2:1 to square while keeping uploads small.
   */
  maxLongEdge: 1536,
  /** JPEG is the only lossy format every target browser can encode from a canvas (Safari can't
   * encode WebP and silently falls back to PNG). */
  mimeType: "image/jpeg",
  /** Tried in order until the frame fits within maxBytes. */
  qualitySteps: [0.85, 0.75, 0.65] as readonly number[],
  /** Upper bound for an analysis upload. The API enforces its own limit in Phase 3. */
  maxBytes: 1_500_000,
} as const;

export interface CapturedFrame {
  blob: Blob;
  width: number;
  height: number;
  mimeType: string;
  /** Frame dimensions as the camera delivered them, before scaling. */
  sourceWidth: number;
  sourceHeight: number;
  capturedAt: Date;
}

export class CaptureError extends Error {
  constructor(
    readonly reason: "no-frame" | "encode-failed" | "too-large",
    message: string,
  ) {
    super(message);
    this.name = "CaptureError";
  }
}

/** Scales (width, height) to fit within maxLongEdge, keeping the aspect ratio. Never upscales. */
export function fitWithin(
  width: number,
  height: number,
  maxLongEdge: number,
): { width: number; height: number } {
  if (width <= 0 || height <= 0) {
    throw new RangeError("Frame dimensions must be positive");
  }
  const scale = Math.min(1, maxLongEdge / Math.max(width, height));
  return {
    width: Math.max(1, Math.round(width * scale)),
    height: Math.max(1, Math.round(height * scale)),
  };
}

function toBlob(canvas: HTMLCanvasElement, type: string, quality: number): Promise<Blob | null> {
  return new Promise((resolve) => canvas.toBlob(resolve, type, quality));
}

/** Captures the frame the video element is showing now. */
export async function captureFrame(
  video: HTMLVideoElement,
  config: typeof CAPTURE_CONFIG = CAPTURE_CONFIG,
  now: () => Date = () => new Date(),
): Promise<CapturedFrame> {
  const sourceWidth = video.videoWidth;
  const sourceHeight = video.videoHeight;
  // HAVE_CURRENT_DATA (2): a frame is available to draw.
  if (video.readyState < 2 || sourceWidth === 0 || sourceHeight === 0) {
    throw new CaptureError("no-frame", "The camera hasn't delivered a frame yet.");
  }

  const { width, height } = fitWithin(sourceWidth, sourceHeight, config.maxLongEdge);
  const canvas = document.createElement("canvas");
  canvas.width = width;
  canvas.height = height;
  const context = canvas.getContext("2d");
  if (!context) {
    throw new CaptureError("encode-failed", "This browser couldn't process the frame.");
  }
  context.imageSmoothingQuality = "high";
  context.drawImage(video, 0, 0, width, height);

  try {
    for (const quality of config.qualitySteps) {
      const blob = await toBlob(canvas, config.mimeType, quality);
      if (!blob) {
        throw new CaptureError("encode-failed", "This browser couldn't encode the frame.");
      }
      if (blob.type !== config.mimeType) {
        throw new CaptureError(
          "encode-failed",
          `This browser encoded ${blob.type || "an unknown format"} instead of ${config.mimeType}.`,
        );
      }
      if (blob.size <= config.maxBytes) {
        return {
          blob,
          width,
          height,
          mimeType: blob.type,
          sourceWidth,
          sourceHeight,
          capturedAt: now(),
        };
      }
    }
    throw new CaptureError("too-large", "The frame is too large to analyse. Try again.");
  } finally {
    // Release the canvas backing store promptly; iOS caps total canvas memory per page.
    canvas.width = 0;
    canvas.height = 0;
  }
}

export function formatBytes(bytes: number): string {
  if (bytes < 1024) {
    return `${bytes} B`;
  }
  if (bytes < 1024 * 1024) {
    return `${Math.round(bytes / 1024)} KB`;
  }
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

export const THUMBNAIL_CONFIG = {
  /** The API keeps at most 320 px on the long edge and 40 KB (PHASE-7-PLAN H4). */
  maxLongEdge: 320,
  maxBytes: 40_000,
  qualitySteps: [0.8, 0.7, 0.6, 0.5] as readonly number[],
} as const;

/**
 * A small JPEG of a captured frame, for history, made only when the user chooses to keep one.
 * Resolves null when this browser can't make one within the limits; the analysis then goes ahead
 * without it.
 */
export async function makeThumbnail(
  frame: Blob,
  config: typeof THUMBNAIL_CONFIG = THUMBNAIL_CONFIG,
): Promise<Blob | null> {
  if (typeof createImageBitmap !== "function") {
    return null;
  }
  let bitmap: ImageBitmap;
  try {
    bitmap = await createImageBitmap(frame);
  } catch {
    return null;
  }
  const canvas = document.createElement("canvas");
  try {
    const { width, height } = fitWithin(bitmap.width, bitmap.height, config.maxLongEdge);
    canvas.width = width;
    canvas.height = height;
    const context = canvas.getContext("2d");
    if (!context) {
      return null;
    }
    context.imageSmoothingQuality = "high";
    context.drawImage(bitmap, 0, 0, width, height);
    for (const quality of config.qualitySteps) {
      const blob = await toBlob(canvas, "image/jpeg", quality);
      if (!blob || blob.type !== "image/jpeg") {
        return null;
      }
      if (blob.size <= config.maxBytes) {
        return blob;
      }
    }
    return null;
  } catch {
    return null;
  } finally {
    bitmap.close();
    canvas.width = 0;
    canvas.height = 0;
  }
}
