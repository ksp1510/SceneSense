# ADR-0006: Capture and prepare analysis frames in the browser

**Status:** Accepted (2026-12-10, Phase 2)

## Context

The analysis pipeline (TDD §5) needs one still frame from the phone camera. TDD §5 step 2 lists the processing: correct orientation, resize, compress, strip metadata, validate size, and upload. This could be done in the browser before upload, or on the server after a full-size upload.

## Decision

The browser prepares the frame:

1. Draw the current video frame to a canvas, scaled so the longest edge is at most 1536 px. It is never upscaled.
2. Encode JPEG at quality 0.85. If the result is over 1.5 MB, try 0.75, then 0.65; if it still doesn't fit, fail with a clear message.
3. Refuse the result if the browser produced any format other than JPEG.

Orientation needs no handling: browsers deliver video frames upright. Re-encoding from a canvas produces a file with no EXIF, so location and device metadata are dropped by construction.

The server will still validate everything it receives (Phase 3): MIME type, decodability, dimensions and size. Client preparation reduces upload size and privacy exposure; it is not a security control.

## Consequences

- **Smaller uploads.** A phone frame is expected to be a few hundred KB instead of several MB, which matters on mobile data in the field. Real sizes are still to be measured on devices.
- **Private by default.** EXIF never leaves the device, and the original full-resolution frame is never transmitted.
- **Lossy before analysis.** The model sees a 1536 px JPEG. This is enough for scene understanding at OpenAI's high-detail resolution. It is not enough for pixel-level measurement, which SceneSense doesn't attempt anyway ([ADR-0005](0005-exposure-not-inferred-from-phone-imagery.md)).
- **Settings in one place.** The values live in `CAPTURE_CONFIG` (`frontend/src/features/camera/capture.ts`). If Phase 3 needs different values per model, they can come from the API.
