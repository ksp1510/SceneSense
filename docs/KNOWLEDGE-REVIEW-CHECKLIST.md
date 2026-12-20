# Reviewing the SceneSense guides

**For:** the owner, or an expert they choose (PHASE-6-PLAN K2).
**What:** the 15 guides in `backend/src/main/resources/knowledge/guides/`. Claude drafted them on 2026-12-20, and every one is `DRAFT`. Until a guide is reviewed, the app shows it labelled "Not yet reviewed". You can hide all drafts with `KNOWLEDGE_SHOW_DRAFTS=false`.

## How to review a guide

1. **Read it as a photographer.** Look for anything wrong, misleading, out of date or unsafe.
2. **Check the facts against the sources.** Each guide lists its sources in the front matter. The facts drawn from each reference are written down in that source's `note` in `knowledge/sources.v1.json`, where Claude recorded checking them against the page on 2026-12-20.
3. **Pay extra attention to statements with no cited source.** These were written from general photography knowledge. The ones worth a second look are listed per guide below.
4. **Check what the guide says about SceneSense.** These statements must match what the app does. They were checked against the engine's data (`photography/heuristics.v1.json`) and code on 2026-12-20. If the engine changes later, the guide must change too.
5. **Edit the text in place** if anything needs changing. Keep to the format: `##` headings with `{#anchor tags}`, then paragraphs and `- ` bullets only. Run `./mvnw test -Dtest=KnowledgeDataTest,RetrievalEvaluationTest` from `backend/`.
6. **Mark it reviewed** by changing `status: DRAFT` to `status: REVIEWED`.
   - Raise `version` by one if you changed the meaning of the text.
   - A status change alone doesn't trigger new embeddings.
7. **Record the review** in the table below: who reviewed it, the date, and any changes. Then open a pull request.

## Per guide

| Guide | Cited references | Uncited statements to check | Statements about SceneSense | Reviewed (who, date) |
|---|---|---|---|---|
| exposure-triangle | Exposure; Exposure value; Film speed | "Choose aperture and shutter first, then ISO" (advice) | How the engine weighs intent and equipment | |
| aperture | F-number; Depth of field; Bokeh | Longer focal length at the same framing softens the background; focus on the nearest eye | Sharpness target two stops below wide open (one for moving subjects); diffraction around f/16 on full frame | |
| shutter-speed | Shutter speed; Image stabilization | ND filters; panning is hand-held; high-resolution sensors show shake sooner | Motion minimums 1/125, 1/250, 1/1000 and 1/2000 s; stabilisation credit capped at 3 stops; 1/60 s floor for people and animals | |
| iso | Film speed; Exposure | "A sharp noisy photo beats a clean blurred one" (advice); auto ISO limits | ISO raised last; warning above the intent's usual limit | |
| focus | Autofocus; Depth of field | Focus-area advice; group focus on the middle row; AF needs contrast | Camera's own mode names for catalogue cameras | |
| metering | Light meter; Metering mode; Sunny 16 rule; Image histogram | Dark scenes come out too light; camera blinkies | No brightness guessed from the phone picture (ADR-0005); compensation suggested as a starting point | |
| white-balance | Color temperature; Raw image format | Presets keep a series consistent; mixed-light advice; daylight preset keeps a sunset warm | none | |
| composition | Rule of thirds; Depth of field | Leading lines, space in front of a subject, converging verticals | Grid on the analyzer preview | |
| lighting | Golden hour; Light meter; Color temperature | Hard and soft light; highlights are harder to recover than shadows; graduated filters | none | |
| landscape | Depth of field; Hyperfocal distance; Golden hour | Focus a third of the way in; about 1 s for smooth water; polariser uneven with wide angles | f/8 starting point | |
| portrait | Depth of field; Bokeh; Autofocus | Arc arrangement for groups; longer focal length flattens features less | f/2.8 single and f/5.6 group starting points; 1/60 s floor | |
| wildlife | Shutter speed; Autofocus; Image stabilization | Monopod and bean bag; ethics section | 1/1000 s and 1/2000 s targets; widest aperture | |
| night | Astrophotography; Film speed; Image stabilization | Long exposures add noise; lenses focus past infinity; minus compensation for city lights | 500 rule as the engine applies it (500 ÷ focal length × crop factor) | |
| macro | Macro photography; Depth of field | Parallel plane; focusing by moving the camera; focusing rail | none | |
| workflows | Raw image format; Image histogram | Pre-shoot checks; order for applying settings | A mode is recommended with each set of settings, with the camera's own name; settings are not applied automatically | |

## Search quality

`RetrievalEvaluationTest` runs the 42 questions in `src/test/resources/knowledge-eval/questions.v1.json`:
- **Today:** keyword search alone found the right section in the top three for 38 of them (0.90).
- **If an edit lowers this below 0.85,** the test fails and names the questions it missed.
- **Semantic search** was measured with real embeddings on 2026-12-20: recall@3 0.98 (41 of 42). Re-measure after large guide edits.
