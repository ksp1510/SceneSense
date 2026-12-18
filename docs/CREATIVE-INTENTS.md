# SceneSense: Creative intents (the seven after Balanced)

**Status:** implemented 2026-12-18 (Phase 5 step 3): extensions E1–E7 in §2 and all seven intents in §3, as proposed. The values are still provisional and await the owner's review; changing one is an edit to its intent file, not to code.
**Inputs:** [PROJECT-INSTRUCTIONS](PROJECT-INSTRUCTIONS.md) §4; [PRD](PRD.md) FR-04; [TDD](TDD.md) §6.4; [CREATIVE-INTENT-BALANCED](CREATIVE-INTENT-BALANCED.md) (the baseline the others vary from); [PHASE-5-PLAN](PHASE-5-PLAN.md); [ADR-0005](adr/0005-exposure-not-inferred-from-phone-imagery.md).

`BALANCED` (default) and `MAXIMUM_SHARPNESS` came first. This document specifies `NATURAL_LANDSCAPE`, `PORTRAIT`, `LOW_LIGHT`, `BOKEH`, `FREEZE_MOTION`, `WILDLIFE` and `MOTION_BLUR`.

Every value here is a **provisional rule of thumb**, with its reason, like the heuristics in PHASE-5-PLAN §3: none comes from the owner or a manufacturer. They live in the versioned intent files, so a photographer can review and change them (Phase 8, expert review) without code changes.

## 1. What the engine couldn't express before step 3

An intent could set: priority weights and adaptive rules; the aperture strategy (the scene's target, or the lens's sweet spot); the hand-holding multiplier; ISO ceilings; whether the aperture may open; whether a tripod is the first answer. The aperture target, the motion floor, the exposure mode and the focus settings all come from the scene. So most of the seven need something new:

| Intent | Needs |
|---|---|
| Natural landscape | Its own aperture target, whatever the scene |
| Portrait | Its own aperture targets (one person, a group); eye detection first |
| Low light | Widest aperture |
| Bokeh | Widest aperture, kept in bright light (an ND filter instead of stopping down) |
| Freeze motion | A faster motion floor; assume some movement; shutter priority; continuous focus and tracking |
| Wildlife | Widest aperture; assume the animal moves; animal detection and tracking first; continuous focus |
| Motion blur | A slow **target** shutter speed (the reverse of the floor); shutter priority; a tripod; ND filter stops in bright light |

## 2. Engine extensions (all implemented)

| # | Extension | Proposal |
|---|---|---|
| E1 | Aperture strategies | Add `WIDE_OPEN` (the lens's widest aperture at the focal length) and `INTENT_TARGET` (the intent's own f-number, optionally per scene category, limited by the lens and the diffraction cap). Existing strategies unchanged. |
| E2 | Motion | Two intent fields: `motionFloorMultiplier` (the motion floor's speed × this; 2 = one stop faster) and `assumedMinimumMotion` (treat the subject as moving at least this much, e.g. animals). Neutral values (1, none) keep Balanced and Maximum sharpness unchanged. |
| E3 | Preferences | Optional intent overrides for the exposure mode, focus mode and the first focus areas to try. The camera's capabilities still decide (a body without animal detection falls back as today). |
| E4 | Too much light | An intent field `whenTooBright`: `STOP_DOWN` (today's behaviour) or `KEEP_APERTURE` / `KEEP_SHUTTER`. When the intent's aperture or shutter speed would need more light reduction than ISO and the camera allow, the engine keeps it and recommends an **ND filter of N stops** (from the meter reading; whole stops, rounded up). Without a meter reading, a conditional note: "in bright light you may need an ND filter". |
| E5 | Blur target (Motion blur) | A `blurTargets` table in the intent: the target shutter speed by what moves. Without a meter reading, `SHUTTER_SPEED` stays `REQUIRES_METERING` (no number, ADR-0005), and the target is shown as a separate constraint, like the shutter floor: a new nullable `shutterTarget` in the API response. With a meter reading, the solver sets the target speed and balances aperture and ISO around it (then ND). |
| E6 | Scene doesn't fit | Every intent still gives settings, with a notice saying what it assumed (e.g. Portrait on a landscape, Motion blur with nothing moving). |
| E7 | Intent picker | Nine intents are too many radio buttons on a phone: a select with the chosen intent's description below it. |

## 3. The intents

Weights are in the order: subject sharpness, exposure preservation, depth of field, noise control, natural colour (they sum to 1). "ISO ceiling" is in stops above base: normal / moving subject / low light.

### 3.1 Natural landscape

**Definition:** a true-to-life landscape: deep depth of field, highlights and shadows kept, clean detail, natural colour.

| | |
|---|---|
| Weights | 0.20, 0.30, 0.30, 0.15, 0.05 |
| Aperture | `INTENT_TARGET` f/8 (f/11 on full frame and larger), limited by the diffraction cap. *Reason: the usual depth-and-sharpness compromise for landscapes.* |
| Shutter | Normal floors; tripod first (slow shutter on a tripod costs nothing). |
| ISO ceiling | 0 / 2 / 1. *Base ISO for the cleanest files; a tripod replaces ISO.* |
| Mode, focus | Aperture priority; single focus; single point a third into the scene. |
| Advice | Bracketing for high dynamic range (exists); a polariser for sky and water reflections (new notice). |
| Adaptive | High dynamic range → exposure preservation ×1.5; moving subject (wind, water) → subject sharpness ×1.3. |
| Doesn't fit | A close subject (portrait, food, macro): still f/8, with a notice that the intent treats the scene as a landscape. |

### 3.2 Portrait

**Definition:** a person, sharp at the eyes, separated from the background, with natural skin tones.

| | |
|---|---|
| Weights | 0.30, 0.20, 0.25, 0.15, 0.10 |
| Aperture | `INTENT_TARGET` f/2.8 for one person, f/5.6 for a group (scene `GROUP` or subject `PEOPLE`), never wider than the lens. *f/2.8 blurs the background while keeping both eyes sharp at head-and-shoulders distance; groups need depth for every face.* |
| Shutter | The still-person floor (1/60 s) or movement; hand-holding ×1. |
| ISO ceiling | 2 / 3 / 3. *A sharp face matters more than a little noise.* |
| Mode, focus | Aperture priority; single focus; face/eye detection first. |
| Advice | Light from the side or a window; a reflector for backlight (backlight advice exists). |
| Doesn't fit | No person or animal detected: a notice that the main subject is treated as the portrait subject. |

### 3.3 Low light

**Definition:** a usable, sharp photograph when light is scarce, without flash.

| | |
|---|---|
| Weights | 0.35, 0.20, 0.10, 0.25, 0.10 |
| Aperture | `WIDE_OPEN`. *Every stop of aperture is a stop less ISO.* |
| Shutter | Normal floors; stabilisation credit applies; tripod first for still scenes. Night sky keeps the star-trail limit. |
| ISO ceiling | 3 / 5 / 5. *Noise is the price of a sharp photograph here.* |
| Mode, focus | Aperture priority; single focus (continuous if moving); single point on a contrasty edge. |
| Advice | Brace the camera, shoot a short burst and keep the sharpest, RAW for noise reduction (RAW advice exists). |
| Doesn't fit | Bright scene: the same settings, with a notice that the light doesn't seem low (ISO falls to base with a meter reading). |

### 3.4 Bokeh

**Definition:** the subject sharp against a soft, blurred background.

| | |
|---|---|
| Weights | 0.25, 0.20, 0.35, 0.15, 0.05 (depth of field here means *shallow*: the ranking favours the widest aperture) |
| Aperture | `WIDE_OPEN`, kept in bright light (`KEEP_APERTURE`): an ND filter instead of stopping down. |
| Shutter | Normal floors; long end of a zoom assumed when no focal length is given (more blur). |
| ISO ceiling | 1 / 3 / 3 |
| Mode, focus | Aperture priority; single focus; face/eye detection for people. |
| Advice | Get closer to the subject, keep the background far behind it, use the longest focal length. |
| Doesn't fit | A distant subject or a landscape: a notice that far subjects show little background blur. |

### 3.5 Freeze motion

**Definition:** a moving subject frozen sharp.

| | |
|---|---|
| Weights | 0.45, 0.20, 0.10, 0.15, 0.10 |
| Aperture | Scene target; may open (`allowApertureOpening`). |
| Shutter | Motion floor ×2 (one stop faster than Balanced: 1/500 s for walking pace, 1/2000 s for sport). Assume at least moderate movement. |
| ISO ceiling | 2 / 5 / 5 |
| Mode, focus | Shutter priority; continuous focus; tracking, then zone. |
| Advice | Burst mode (a notice; there is no drive-mode setting); pre-focus where the action will be. |
| Doesn't fit | Nothing moving: a notice that the settings guard against sudden movement. |

### 3.6 Wildlife

**Definition:** an animal or bird, sharp at the eye, often far away and unpredictable.

| | |
|---|---|
| Weights | 0.40, 0.20, 0.10, 0.20, 0.10 |
| Aperture | `WIDE_OPEN`. *Long lenses are slow; every stop helps the shutter speed.* |
| Shutter | Assume at least slow movement (animals move); birds in flight 1/2000 s (exists); hand-holding ×1 at the long end. |
| ISO ceiling | 2 / 5 / 5 |
| Mode, focus | Aperture priority (shutter priority for fast subjects, as today); continuous focus; animal detection, tracking, then zone. |
| Advice | Burst mode; the longest focal length; keep your distance. |
| Doesn't fit | No animal or bird: a notice that the main subject is treated as wildlife. |

### 3.7 Motion blur

**Definition:** movement shown as blur (silky water, light trails, a panned subject) while the still parts stay sharp.

| | |
|---|---|
| Weights | 0.25, 0.25, 0.20, 0.20, 0.10 |
| Aperture | Scene target; in bright light, stop down to the diffraction cap before anything else. |
| Shutter | A **target**, no faster than: a moving subject (panning) 1/30 s; water, wind or crowds 1/2 s; light trails at night 4 s. *Common starting points for each effect.* Kept in bright light (`KEEP_SHUTTER`): ND filter stops from the meter reading. |
| ISO ceiling | 0 / 0 / 1. *Base ISO: the long shutter speed needs less light, not more.* |
| Mode, focus | Shutter priority; single focus (continuous for panning); a tripod for anything slower than the shake floor. |
| Advice | Tripod and a remote or 2-second timer; for panning, follow the subject through the shot. |
| Doesn't fit | Nothing moving: a notice that a long exposure will look like a normal photograph. |

## 4. Acceptance criteria (every intent)

- The engine never throws for any scene, equipment or meter reading the API accepts; every fixed value is within the equipment (the sweep in `EngineEdgeCasesTest` covers all nine intents).
- Without a meter reading, shutter speed is never a number (including Motion blur, whose target is a separate constraint).
- Each intent's defining behaviour has a test: Natural landscape f/8–f/11 at base ISO; Portrait f/2.8 one person and f/5.6 group with eye detection; Low light and Bokeh wide open; Bokeh keeps the aperture and gives ND stops in bright light; Freeze motion one stop faster than Balanced; Wildlife animal detection and an assumed moving subject; Motion blur's target speed and ND stops.
- Balanced and Maximum sharpness behave as before: their intent files only gained the new fields with neutral values (multiplier 1, no assumed motion, no preferences, `STOP_DOWN`, no blur targets), and their existing tests pass unchanged.

All four are covered by `IntentBehaviourTest` (19 tests), `EngineEdgeCasesTest` and `PhotographyDataLoaderTest`.
