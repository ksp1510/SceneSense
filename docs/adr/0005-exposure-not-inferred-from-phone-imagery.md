# ADR-0005: Exposure is never inferred from phone imagery

**Status:** Accepted, 2026-12-10 (applies from Phase 3; engine work in Phase 5)

## Context

SceneSense observes a scene through the phone's camera and recommends settings for a *different* camera. It is tempting to estimate scene brightness from the phone frame and derive a shutter speed. That would not be reliable:

- **Processed frames:** phone frames have already been processed by auto-exposure, HDR merging and tone mapping. Pixel values do not map to scene luminance.
- **No exposure metadata:** frames captured through `getUserMedia` and a canvas carry no EXIF, so the phone's exposure time and ISO are unknown.
- **Inconsistent camera controls:** where browsers expose exposure controls (some Android builds), they are inconsistent across devices.

The TDD (§6.2–6.3) and PRD (§6.4) already require that estimates are never presented as measurements.

## Decision

1. **Evidence about content only.** The phone frame is evidence about scene content: subject, movement, contrast pattern, light direction and colour cast. It is never evidence about exposure. The vision model returns no exposure values.
2. **Status and evidence on every value.** Every recommended value carries a **status** and an **evidence source**:

   | Status | Meaning |
   |---|---|
   | `FIXED` | A single value |
   | `RANGE` | A range of acceptable values |
   | `REQUIRES_METERING` | Depends on a meter reading the app does not have |
   | `UNSUPPORTED_BY_EQUIPMENT` | The equipment cannot achieve it |

   | Evidence source | Meaning |
   |---|---|
   | `SCENE_INFERENCE` | Inferred from the scene |
   | `EQUIPMENT_SPEC` | Taken from the camera or lens specification |
   | `USER_METER_READING` | Computed from the user's meter reading |
   | `USER_INPUT` | Entered by the user |

   The UI never shows a `REQUIRES_METERING` value as a number.
3. **Camera-meter loop (Phase 5).**
   1. The engine chooses intent-driven settings: aperture for depth of field, a minimum shutter speed for motion and focal length, and an ISO ceiling.
   2. The user enters the metered reading from their real camera.
   3. The engine computes exact equivalent exposures with EV₁₀₀ = log₂(N²/t) − log₂(ISO/100).
   4. Every result is validated against the equipment's limits.

## Consequences

- **First-screen recommendations:** they will often show "meter on your camera" for shutter speed, rather than an invented number. This is the honest result, and the meter loop turns it into exact values.
- **Data model:** the recommendation schema needs status and evidence fields from Phase 5.
