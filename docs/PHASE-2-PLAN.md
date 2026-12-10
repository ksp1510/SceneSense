# SceneSense: Phase 2 plan (camera integration)

**Status:** Implemented on 2026-12-10. The owner asked to start Phase 2 directly, so there was no separate approval step. The decisions below were made during implementation; each can be revisited. None changes the architecture: Phase 2 is frontend-only and adds no backend endpoint.
**Inputs:** [PRD](PRD.md) §B and FR-01, [TDD](TDD.md) §5 (steps 1–2) and §12, [PROJECT-INSTRUCTIONS](PROJECT-INSTRUCTIONS.md) §6 and §9.

## 1. Scope

**Delivered**

- `useCamera` hook:
  - opens the rear camera on request;
  - manages the stream's lifecycle;
  - switches cameras;
  - controls the torch where supported;
  - reads the permission state;
  - classifies errors;
  - stops the camera when you close it, leave the screen, or hide the page.
- Live preview at the stream's true aspect ratio, with a rule-of-thirds grid and a "Camera on" indicator.
- Still-frame capture: canvas → scale to analysis size → JPEG, with a size limit.
- Review of the captured frame (Retake, Discard). The frame is held in memory only.
- Error and permission states, each with a specific message and recovery action.
- Playwright browser tests with Chromium's fake camera, run in CI.

**Not in Phase 2**

| Item | Where |
|---|---|
| Uploading the frame and the Analyze action | Phase 3. The review screen says so; there is no dead button. |
| Optional manual scene description (PRD §B) | Phase 3, alongside the analysis request it accompanies |
| Saving captures (with consent) | Phase 7 |
| Testing on real Android and iOS devices | Owner, using the checklist in §4. Not done in this environment. |

## 2. Decisions

| # | Decision | Choice | Reason |
|---|---|---|---|
| P1 | Analysis frame size | Longest edge **1536 px**, never upscaled | OpenAI's high-detail vision input scales images to a short side of at most 768 px. 1536 px on the long edge preserves that for every aspect ratio from 2:1 to square, and keeps uploads small (a few hundred KB expected; to be measured on devices). Set in `CAPTURE_CONFIG`. |
| P2 | Encoding | **JPEG**, quality 0.85 → 0.75 → 0.65 until ≤ 1.5 MB | Safari can't encode WebP from a canvas and silently returns PNG instead. A frame in an unexpected format is refused, not uploaded. |
| P3 | Orientation and metadata | Rely on the browser | Video frames arrive upright, with `videoWidth`/`videoHeight` already rotated. Re-encoding from a canvas carries no EXIF, so no location or device data leaves the phone. See [ADR-0006](adr/0006-client-side-frame-capture.md). |
| P4 | When the camera starts | Only when the user taps **Start camera**. It doesn't start automatically, even if permission was granted earlier. | PROJECT-INSTRUCTIONS §9: "Request permission only when required." The camera indicator never turns on just because a screen was opened. |
| P5 | Camera after capture | **Stopped**; Retake reopens it | Nothing needs the stream after capture. Keeping it running would leave the indicator on, drain the battery and record nothing useful. Reopening costs about half a second. |
| P6 | Hidden page | Stop the stream and show **Camera paused**; the user resumes it | "Do not record in the background." Mobile browsers also suspend hidden pages' cameras unpredictably; an explicit pause makes it consistent. |
| P7 | Layout | Full-screen camera view covering the tab bar while live | As foreseen in the UI design guide. The preview uses `object-contain` inside a box with the stream's aspect ratio, so the preview and grid show exactly what is captured (no cropping). |
| P8 | Camera switching | Toggle `facingMode` between `environment` and `user`, offered only when more than one camera is reported | Device ids vary by browser and phones list several rear lenses. Many phones can't open two cameras at once, so the old stream is stopped first. Only the front camera is mirrored, and only in the preview. |
| P9 | Torch | Shown only when `getCapabilities().torch` is true; hidden if the device refuses | Chrome on Android supports it; iOS Safari generally doesn't. A control that does nothing is worse than none. |
| P10 | Browser tests | Playwright, Chromium only, against the production build, API mocked with `page.route` | Chromium has a fake camera (`--use-fake-device-for-media-stream`), so the real `getUserMedia`, playback, canvas and JPEG paths run. WebKit and Firefox have no equivalent that works in CI, so iOS Safari must be tested on a device. |

## 3. Structure

```text
frontend/src/features/camera/
├── camera-errors.ts       Availability check, DOMException → error kind, user-facing copy
├── media.ts               getUserMedia constraints, track description, torch, device count, permission query
├── capture.ts             fitWithin, captureFrame (canvas → JPEG), CAPTURE_CONFIG
├── use-camera.ts          Stream lifecycle state machine: idle → starting → live / paused / error
├── scene-analyzer.tsx     Screen: chooses start panel, camera view or review
└── components/
    ├── camera-start.tsx   Explainer, Start/Resume, error panel
    ├── camera-view.tsx    Full-screen live view and controls
    ├── camera-preview.tsx Video at true aspect ratio + grid
    ├── composition-grid.tsx
    └── capture-review.tsx Captured frame, details, Retake/Discard
frontend/e2e/              Playwright specs and API mocks
frontend/src/test/fake-media.ts  MediaDevices stand-in for jsdom tests
```

## 4. Device test checklist (owner)

The camera needs a secure context, so a phone can't use `http://<laptop-ip>:3000`.

- **Android:** connect by USB with debugging on, run `adb reverse tcp:3000 tcp:3000`, then open `http://localhost:3000` in Chrome on the phone.
- **iOS:** needs real HTTPS, either the Phase 1b deployment or an HTTPS tunnel to port 3000.

| Check | Android Chrome | iOS Safari |
|---|---|---|
| Permission prompt appears only after tapping Start camera | | |
| Rear camera opens by default; preview is upright and not mirrored | | |
| Rotate the phone: preview and capture stay upright | | |
| Switch camera (front preview mirrored, front capture not mirrored) | | |
| Flashlight toggles (Android); hidden on iOS | | |
| Capture: details show ≤ 1536 px on the long edge and ≤ 1.5 MB | | |
| Lock the screen, unlock: "Camera paused", indicator off | | |
| Deny permission: blocked message; re-allow in settings → Try again works | | |
| Leave the screen: OS camera indicator turns off | | |
| Readability of the dark UI in direct sunlight (UI guide open question) | | |
