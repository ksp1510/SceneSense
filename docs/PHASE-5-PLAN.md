# SceneSense: Phase 5 plan (photography intelligence)

**Status:** Step 1 (the engine) implemented on 2026-12-17. The owner asked to start Phase 5 with `MAXIMUM_SHARPNESS` as the canonical intent name. Step 2 (API and screens) waits on the equipment decision in §5.
**Inputs:** [PROJECT-INSTRUCTIONS](PROJECT-INSTRUCTIONS.md) §3C, §4 and §6; [TDD](TDD.md) §6; [CREATIVE-INTENT-BALANCED](CREATIVE-INTENT-BALANCED.md); [ADR-0005](adr/0005-exposure-not-inferred-from-phone-imagery.md).

## 1. Scope

**Step 1: delivered**

- `com.scenesense.photography`: a deterministic settings engine with no Spring and no AI in its core.
  - **Exposure maths:** EV₁₀₀, and the standard third-stop scales for aperture, shutter speed and ISO. Calculations run in stops, and values are rounded to nominal camera values only at the end.
  - **Intents as versioned data:** `photography/intents/*.json`, validated at startup. `BALANCED` (the default) and `MAXIMUM_SHARPNESS` are configured.
  - **Heuristics as versioned data:** `photography/heuristics.v1.json`. Motion shutter speeds, stabilisation credit, diffraction, sweet spot and aperture targets per scene, each with its reason.
  - **Scene adapter:** turns `SceneFacts` v1 into the engine's input. Low-confidence or unknown movement is treated as one level faster, and the assumption is recorded.
  - **Recommendation:** shooting mode, aperture, shutter speed, ISO, focus mode, focus area, metering, white balance, exposure compensation and extra equipment. Each setting has a status and an evidence source (ADR-0005), plus a reason, expected result, trade-offs and adjustment advice.
  - **Camera-meter loop:** from the user's metered exposure, the engine solves exact settings that respect the shutter floor, the ISO ceilings and the equipment's limits.
  - **Ranking:** candidate exposures are scored with the intent's weights (TDD §6.5). Invalid combinations are rejected before ranking. The ranking picks the alternatives.
  - **Compatibility validation:** every output is within the camera and lens limits, or marked `UNSUPPORTED_BY_EQUIPMENT`.
- Unit tests for the maths, the heuristics, the intents and the engine's behaviour.

**Not in step 1**

| Item | Where |
|---|---|
| `POST /recommendations`, intent picker, settings screen, meter-reading input | Step 2, after the equipment decision (§5) |
| The other seven intents (`BOKEH`, `FREEZE_MOTION`, `MOTION_BLUR`, `LOW_LIGHT`, `NATURAL_LANDSCAPE`, `PORTRAIT`, `WILDLIFE`) | Later, each needing a written spec like Balanced's. The engine refuses an unconfigured intent. |
| Verified camera and lens data | Phase 4 (decision 2) |
| Manufacturer names for modes (Av, A, Matrix, Evaluative) | With Phase 4's manufacturer data. The engine uses neutral names. |
| Knowledge-base citations in explanations | Phase 6. Explanations are reason codes with templated text, so citations can be added. |

## 2. Decisions

| # | Decision | Choice | Reason |
|---|---|---|---|
| P1 | Intent list | The nine intents in PROJECT-INSTRUCTIONS §4. `MAXIMUM_SHARPNESS`, not TDD's `MAXIMUM_DETAIL`; the PRD's "Cinematic" is dropped. | Owner's decision, 2026-12-17 (roadmap decision 1) |
| P2 | Intents built first | `BALANCED` and `MAXIMUM_SHARPNESS` | Balanced is the required default and the baseline the others vary from (Balanced spec §8) |
| P3 | Arithmetic | Integer third stops. Aperture index = 6·log₂N, shutter index = −3·log₂t, ISO index = 3·log₂(ISO/100). EV₁₀₀ = (aperture + shutter − ISO) / 3. | Nominal camera values are third stops: f/5.6 is 2^2.5 ≈ 5.66 and 1/125 s is about 1/128. Exact arithmetic avoids drift, and labels are the nominal values cameras show. |
| P4 | Shutter speed without a meter reading | `REQUIRES_METERING`, with no number. The slowest acceptable speed (the *shutter floor*, from motion and camera shake) is a separate constraint. | ADR-0005 |
| P5 | Exposure compensation without a meter reading | A direction (none, reduce if highlights clip, increase for a backlit subject), never a number | ADR-0005 |
| P6 | Focal length | An optional input. When missing, the lens's long end is assumed: the slowest-to-handhold case, and the narrowest maximum aperture on a variable-aperture zoom. The assumption is recorded. | The phone frame can't tell which focal length the user will use |
| P7 | Variable-aperture zooms | Past the wide end, the tele-end maximum aperture applies | Interpolating the curve would invent specifications |
| P8 | Stabilisation credit | The specified stops, capped at 3; 2 stops when stabilised but unspecified; none when unknown. Lens and body credits are not added together. | Manufacturer figures are laboratory (CIPA) results; real hand-holding gains are lower |
| P9 | Shake floor | 1 / (focal length × crop factor × intent multiplier), relaxed by the stabilisation credit. Balanced ×1, Maximum sharpness ×2. | The reciprocal rule; a stricter version for high-resolution detail |
| P10 | When the shutter floor can't be met | Raise ISO up to the intent's ceiling; then open the aperture if the intent allows it, or if the floor comes from subject motion. Then: for camera shake, go back to the intended aperture at base ISO on a tripod (a slow shutter speed costs nothing on a tripod); for subject motion, raise ISO up to the camera's maximum with a noise warning, then warn of motion blur. | A tripod fixes shake but not motion. Balanced spec: don't sacrifice subject sharpness to minimise ISO. |
| P11 | Diffraction | Cap the aperture at f/16 full-frame equivalent (f/16 ÷ crop factor) | A sensor-size rule of thumb. It doesn't depend on pixel count, which the profiles may not include. |
| P12 | Maximum sharpness aperture | Two stops below maximum aperture (the usual lens sweet spot), one stop for a fast-moving subject; at least the scene's depth target, at most the diffraction cap | The common optimum for lens sharpness; still enough depth for the scene; shutter speed matters more for fast subjects |
| P13 | Ranking weights | Intent priorities: subject sharpness → shutter margin; depth of field → aperture distance from target; noise → ISO above base; exposure preservation → dynamic range (ISO). Natural colour affects white balance, not exposure ranking. | Five priorities in the Balanced spec, four of which bear on an exposure choice |
| P14 | Unusable frame | Recommendations are still produced, with a warning first | The user can still learn from them; the results screen already warns |
| P15 | Explanations | Reason codes with templated British English text, generated by the engine | PROJECT-INSTRUCTIONS §10: no photography calculations in AI prompts. The knowledge base adds citations in Phase 6. |
| P16 | Alternatives | With a meter reading: the best-ranked equivalent exposures, each at least a stop of aperture from the primary and from each other. Candidates scoring below 60% of the best are dropped, and Maximum sharpness never offers an aperture past the diffraction cap. On a tripod only the subject's own limit counts against a candidate. Without a meter reading: stop changes (more depth, faster shutter, tripod at base ISO) that the equipment and diffraction allow | A third of a stop is the same photograph |
| P17 | Subjects that limit the shutter speed even on a tripod | A still person or animal: 1/60 s. Stars: 500 ÷ (focal length × crop factor) seconds. Both are treated like subject motion, so the solver raises ISO and opens up instead of going back to base ISO on a tripod. Shown as the shutter floor's `tripodLimit`. | A tripod at base ISO would blur a person and let stars trail |

All heuristic values (motion speeds, multipliers, aperture targets, weights for `MAXIMUM_SHARPNESS`) are provisional starting points. They are recorded with reasons in the versioned files, so they can be reviewed by a photographer (Phase 8, expert review) and changed without code changes.

## 3. Heuristic values (v1)

| Heuristic | Value | Reason |
|---|---|---|
| Slow subject (strolling person, swaying branch) | 1/125 s | Common minimum for a slowly moving subject |
| Moderate (walking, children playing) | 1/250 s | Common minimum for walking pace |
| Fast or unpredictable (running, sport) | 1/1000 s | Common minimum to freeze action |
| Fast or unpredictable bird | 1/2000 s | Wingbeats need faster speeds |
| Stabilisation | 2 stops default, 3 maximum | See P8 |
| Diffraction | f/16 full-frame equivalent | See P11 |
| Sweet spot | 2 stops below maximum; 1 stop for a fast subject | See P12 |
| Still person or animal | 1/60 s | See P17 |
| Star trails | 500 ÷ (focal length × crop factor) s | See P17 |

Balanced aperture targets by scene follow Balanced spec §2.3: landscape, cityscape and architecture f/8; group f/5.6; portrait f/2.8; street, interior, food, still life f/5.6; macro f/8; wildlife, sport, event and night sky at maximum aperture. Each is limited by the lens and by the diffraction cap.

## 4. Engine flow

1. **Adapt the scene:** effective movement, subject type, light source, challenges and flags.
2. **Resolve the intent:** load the profile, then apply its scene-adaptive weight rules (moving subject, depth scene, low light, high dynamic range).
3. **Resolve the equipment:** focal length, maximum aperture at that focal length, diffraction cap, stabilisation credit, ISO and shutter limits in third stops.
4. **Choose the aperture:** from the intent strategy.
5. **Shutter floor:** the faster of the motion floor and the shake floor.
6. **ISO range:** base to the intent's ceiling for the scene.
7. **Without a meter reading:** aperture fixed; shutter `REQUIRES_METERING` with its floor; ISO a range. **With one:** the solver in P10 gives exact values.
8. **Focus, metering, white balance, compensation and equipment advice** from the scene and the camera's capabilities.
9. **Alternatives:** ranked equivalent exposures (with a meter reading) or stop changes (without one).
10. **Validate everything** against the equipment, then assemble the explanations.

## 5. Decision needed before step 2

How should the user's equipment reach the engine until Phase 4's verified catalogue exists?

- **A. The user enters their own gear:** camera ISO and shutter range, sensor format, lens focal range and apertures, stabilisation. Evidence `USER_INPUT`, shown as such.
- **B. Generic profiles by sensor format:** for example "APS-C body, standard zoom". Unknown limits stay unknown, and the engine warns instead of guessing. PROJECT-INSTRUCTIONS §5 requires generic profiles in any case.
- **C. Both:** a generic profile to start, edited into the user's own values.

Related, to settle in step 2: values limited by a `GENERIC` or `MOCK` profile currently report the evidence `EQUIPMENT_SPEC`, which reads as verified specifications. ADR-0005's evidence list may need a separate value (or a flag) for unverified equipment data.
