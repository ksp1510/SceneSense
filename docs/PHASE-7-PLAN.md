# SceneSense: Phase 7 plan (history and feedback)

**Status:** approved by the owner on 2026-12-18, including H1–H9. Steps 7a (history backend), 7b (screens) and 7c (compare) implemented on 2026-12-18; see §10–§12.
**Inputs:** [PROJECT-INSTRUCTIONS](PROJECT-INSTRUCTIONS.md) §6 (History, screen 12) and §9 (camera privacy); [PRD](PRD.md) §3.F, FR-08, FR-09; [TDD](TDD.md) §10 (endpoints), §14 (data privacy), Phase 7; [DATABASE-SCHEMA](DATABASE-SCHEMA.md) (`scene_analyses`, `ai_usage`).

## 1. Goal and scope

Today every successful analysis is already stored (`scene_analyses`, Phase 3), but the user can't list or delete them, and the History tab is a placeholder. A recommendation is recalculated on demand and never stored (PHASE-5-PLAN S4). The captured frame never leaves page memory except for the one upload, and is never stored.

Phase 7 lets the user **find their past analyses, get settings for them again, keep the recommendations that worked, note what happened and tell us how it turned out**, and **delete any of it**.

**In scope**

- History: the user's analyses, newest first, with the scene, subject and date; open one to see its scene analysis and get settings again with any equipment and intent.
- Saved recommendations: keep a recommendation as it was shown, star favourites, and see which camera and lens it was for.
- Notes on an analysis.
- Feedback on a saved recommendation (FR-09's outcomes).
- Deletion: one analysis with everything attached, one saved recommendation, or the whole history.
- Optional thumbnail, kept only with the user's consent for that analysis.
- Comparing two saved recommendations for the same scene.
- Privacy copy on the Analyzer and in History: what is kept, why, and how to delete it.

**Not in Phase 7**

| Item | Where |
|---|---|
| Changing recommendations automatically from feedback | Not planned: the engine stays deterministic and reviewable; feedback is stored for the owner to review (H8) |
| Analysing the photo the user took with their camera ("coach") | PRD §8, future |
| Account deletion | Before public launch, with email verification (roadmap open decision 6) |
| Exporting history | Later |
| Storing full-size images, or images in S3 | Not planned (H4) |

## 2. Decisions

| # | Decision | Proposed | Why |
|---|---|---|---|
| H1 | What history lists | **Every analysis, automatically.** Analyses are already stored; history makes them visible and deletable. The Analyzer says "Saved to your history" with a link to delete. | Each analysis is a paid model call the user expects to come back to. Making it opt-in would hide data that is already kept. |
| H2 | Recommendations in history | **Saved only when the user taps Save.** A saved recommendation stores what was asked (equipment as named, intent, focal length, meter reading) **and the response as shown** (a snapshot). | Re-running later can give different settings after an engine, intent or catalogue change, and a saved kit can be edited or deleted. The snapshot keeps what the user saw; "Get settings again" always uses today's engine. Saving every run would fill history with intent experiments. |
| H3 | Favourites | **A star on a saved recommendation**; History can show starred ones only. | PRD "save favourite configurations". A separate favourites list would duplicate saved recommendations. |
| H4 | Images | **No image by default. With the user's consent for that analysis, a small thumbnail** (longest side 320 px, JPEG, ≤ 40 KB) made in the browser and stored with the analysis in MongoDB. The consent checkbox sits on the captured-frame screen, unticked. The thumbnail can be removed later, and goes with the analysis. | PROJECT-INSTRUCTIONS §9: no captured image kept without consent. A thumbnail is what history needs to recognise a scene; full images and S3 add cost and risk for little gain. 40 KB × thousands still fits the free Atlas tier. |
| H5 | Notes | **One note per analysis**, ≤ 1,000 characters, plain text. | Where and when the photo was taken, what worked: it belongs to the scene. One field keeps the UI simple. |
| H6 | Deletion | **Hard delete**, after an inline confirmation naming what goes: one analysis (with its saved recommendations, note, feedback and thumbnail), one saved recommendation, or all history. `ai_usage` records stay for cost tracking but lose their `analysisId`. | PROJECT-INSTRUCTIONS §9 "deletion controls for saved analyses". Cost records hold no scene content, so keeping them breaks no promise; unlinking them means nothing points at deleted data. |
| H7 | Retention | **Kept until the user deletes it.** No automatic expiry in Phase 7; the privacy copy says so. | A time limit would delete notes and favourites people want to keep. The owner can add one later (and must before public launch if counsel requires it). |
| H8 | Feedback | **On a saved recommendation**: FR-09's outcomes as checkboxes (worked; too bright; too dark; subject blurry; background blur insufficient; subject not in focus; too much noise), plus an optional comment ≤ 500 characters. One feedback per saved recommendation, editable. **Stored only**; nothing changes recommendations automatically. | "Feedback may be used to improve subsequent recommendations" (FR-09): the owner reviews it and changes intents or heuristics through reviewed data files, like every other engine change. |
| H9 | Limits | 50 saved recommendations per analysis; per-user write allowance for history writes (60/hour, configurable, like equipment); history pages of 20. | Bounded storage and abuse protection with the existing rate-limit machinery. |

## 3. Data

### 3.1 `scene_analyses` (changed)

| Field | Change |
|---|---|
| `note` | New: string \| null, ≤ 1,000 characters |
| `thumbnail` | New: `{ mimeType: "image/jpeg", width, height, bytes, data: BinData }` \| null; only with consent |
| `updatedAt` | New: date of the last note or thumbnail change |

Existing documents get null fields. Listing uses the existing `{ userId: 1, createdAt: -1 }` index.

### 3.2 `saved_recommendations` (new)

| Field | Type | Notes |
|---|---|---|
| `_id` | ObjectId | |
| `userId` | string | Owner; every read and write is filtered by it |
| `sceneAnalysisId` | string | The analysis it belongs to (same owner) |
| `request` | object | `CreateRecommendationRequest` as sent: equipment as named, intent, focal length, meter reading |
| `response` | object | `RecommendationResponse` as shown, stored as returned |
| `engineVersion`, `intentVersion`, `heuristicsVersion` | string / int | Copied from the response, for queries and support |
| `equipmentLabel` | string | "Canon EOS R6 Mark II with RF24-105mm", from the response, so the list needs no lookups |
| `favourite` | bool | |
| `feedback` | object \| null | `{ outcomes: [...], comment, updatedAt }` |
| `createdAt`, `updatedAt` | date | |

| Index | Keys |
|---|---|
| `ix_saved_recommendations_user_analysis` | `{ userId: 1, sceneAnalysisId: 1, createdAt: -1 }` |
| `ix_saved_recommendations_user_favourite` | `{ userId: 1, favourite: 1, createdAt: -1 }` |

The snapshot holds no image and no personal data beyond what the user entered for their gear.

## 4. API

| Method | Path | Purpose |
|---|---|---|
| GET | `/scene-analyses?cursor=…&limit=20&favourites=true` | History, newest first: id, date, scene category, subject, thumbnail flag, saved count, favourite count, note excerpt; cursor paging |
| GET | `/scene-analyses/{id}` | Gains `note`, `hasThumbnail`, `savedRecommendations` (summaries) |
| GET | `/scene-analyses/{id}/thumbnail` | The JPEG, owner only, `Cache-Control: private` |
| PUT | `/scene-analyses/{id}/note` | Set or clear the note |
| DELETE | `/scene-analyses/{id}/thumbnail` | Remove the thumbnail |
| DELETE | `/scene-analyses/{id}` | Delete the analysis and everything attached (H6) |
| DELETE | `/scene-analyses` | Delete all history (requires `?confirm=all`) |
| POST | `/scene-analyses` | Gains an optional `thumbnail` part, accepted only with `keepThumbnail=true`; validated like the frame (JPEG signature, size, dimensions) |
| POST | `/saved-recommendations` | Save: `{ sceneAnalysisId, request }`; the server runs the engine again and stores that response, so a client can't store settings the engine didn't produce |
| GET | `/saved-recommendations/{id}` | One, with its snapshot and feedback |
| PUT | `/saved-recommendations/{id}/favourite` | `{ favourite: true \| false }` |
| PUT | `/saved-recommendations/{id}/feedback` | Set or replace the feedback |
| DELETE | `/saved-recommendations/{id}` | Delete one |

All are signed-in and owner-only: another user's id is `404`, as elsewhere. The TDD's `POST /recommendations/{id}/feedback` becomes feedback on a saved recommendation, because unsaved recommendations have no id (H2).

## 5. Screens

- **History** (`/history`): a list of analyses, newest first, with thumbnail (or a scene icon), scene category, subject, date, and counts of saved and starred recommendations; a Favourites filter; "Load more". Empty state explains that analyses appear here and how to delete them. "Delete all history" at the bottom, with an inline confirmation that names the count.
- **Analysis** (`/history/analysis?id=…`; a query parameter keeps the route static, as for `/equipment/edit`): the scene analysis view from the Analyzer, the note, the saved recommendations for it, and the recommendation panel to get settings again. Delete the analysis or its thumbnail.
- **Saved recommendation**: the recommendation view from its snapshot, labelled with when it was saved and for which equipment, and "Settings may differ if you get them again today" when the engine version has changed. Star, feedback form, delete.
- **Compare**: pick two saved recommendations of one analysis and see them side by side, setting by setting, with differences highlighted.
- **Results screen** (Analyzer and Analysis): a Save button next to the recommendation; after saving, a link to it.
- **Analyzer**: "Keep a small thumbnail in my history" checkbox (unticked) on the captured-frame screen; after analysis, "Saved to your history · Delete".
- **Home**: the three most recent analyses linking to History.

## 6. Steps

| Step | Delivers | Depends on |
|---|---|---|
| 7a. History backend | `scene_analyses` changes, listing, notes, thumbnail upload with consent, deletion (one and all), `ai_usage` unlinking; `saved_recommendations` with save (engine run on the server), favourite, feedback, delete; indexes, limits, rate limit; API and schema docs | Phases 3 and 5 |
| 7b. History screens | History list, Analysis screen with re-run and notes, Save on results, saved recommendation view with star and feedback, deletion flows, thumbnail consent and creation in the browser, Home recent list, privacy copy | 7a |
| 7c. Compare | The compare view | 7b |

## 7. Tests

- **Backend (integration):** list paging and favourites filter; owner-only for every endpoint; note limits; thumbnail refused without consent, wrong type, oversize or bad signature; deleting an analysis removes its saved recommendations and thumbnail and unlinks `ai_usage`; delete-all touches only the caller's data; save runs the engine and ignores any client-sent response; saved-recommendation limit; feedback validation; rate limit.
- **Frontend:** history list states (loading, empty, error, paging, filter); analysis screen; save, star, feedback; each deletion's confirmation; thumbnail made at ≤ 320 px and only sent when ticked; compare highlights differences.
- **Playwright:** analyse with thumbnail consent → appears in History → save a recommendation → star and give feedback → delete the analysis → gone, with the API mocked using captured responses.

## 8. Documents to update

API-SPECIFICATION, DATABASE-SCHEMA, ARCHITECTURE, UI-DESIGN-GUIDE, TESTING-STRATEGY, TDD §14 (what is kept and for how long), CHANGELOG, README, roadmap; "as built" notes in this plan after each step.

## 9. Risks

| Risk | Mitigation |
|---|---|
| Thumbnails grow the free database | Size cap (H4), consent default off; storage visible in the owner's Atlas metrics |
| Users believe deleted data lingers in backups | Privacy copy says deletion is immediate in the app; backups follow Atlas's schedule (stated in DEPLOYMENT) |
| Snapshots diverge from today's engine and confuse users | The saved view says when it was saved and flags a changed engine version (§5) |
| Feedback is mistaken for automatic learning | Copy says feedback helps improve SceneSense, not that it changes the next result (H8) |

## 10. Step 7a as built

Step 7a delivered §3 and §4. These details differ from the plan or add to it:

| Plan | As built | Why |
|---|---|---|
| `POST /saved-recommendations` takes `{ sceneAnalysisId, request }` | It takes the same body as `POST /recommendations` | One request shape for both; the analysis id is already in it |
| A write allowance for history writes (H9) | Saving, notes, stars and feedback share it; **deletions are never limited** | A user must always be able to remove their data (H6) |
| Feedback outcomes as checkboxes (H8) | `WORKED` can't be combined with a problem outcome | The combination contradicts itself |
| — | The history list gives `total`, for "Delete all (23)" and the empty state | The confirmation names what goes (H6) |
| — | `GET /scene-analyses/{id}` moved from the analysis controller to the history controller | It now assembles the note and saved summaries; creating an analysis stays in `analysis` |

The thumbnail is checked like the frame (JPEG signature, full decode) with its own limits: at most 40 KB, at most 320 px on the long edge, at least 16 px on the short edge. Because it needs the bearer token, the web app will fetch it and show it from a blob URL (step 7b).

Tests: `HistoryIT` (10), `HistoryLimitsIT` (1), two new thumbnail tests in `SceneAnalysisIT`, the new indexes in `HealthIT`. Full backend run: 284 unit and 84 integration tests pass.

## 11. Step 7b as built

Step 7b delivered the §5 screens except Compare (step 7c). Differences and additions:

| Plan | As built | Why |
|---|---|---|
| Saved recommendation screen, route not named | `/history/saved?id=…` | Static route with a query parameter, like `/history/analysis` |
| "Settings may differ… when the engine version has changed" | The API adds `currentEngineVersion` to each saved recommendation; the screen compares it with the saved `engineVersion` | The web app has no other way to know the running engine version, and hardcoding it would go stale at the next release |
| Thumbnail creation in the browser | Made from the captured frame when Analyze is tapped, only if the box is ticked: 320 px on the long edge, JPEG quality lowered until ≤ 40 KB. If it can't be made, the analysis goes ahead without a thumbnail (and without `keepThumbnail`) and says so | A failed thumbnail mustn't cost the user the analysis |
| "Saved to your history · Delete" | Also links to the analysis in History, and Delete leaves the results | Saving settings against a deleted analysis would fail |
| Home: three most recent analyses | Hidden until there is one; the Phase 7 card on Home now names Compare | Nothing to show before the first analysis |

Thumbnails need the bearer token, so the web app fetches them as Blobs and shows them through object URLs revoked with the image. The recommendation schema is used to read saved snapshots, so fields added to it later must be optional or defaulted (noted on the schema).

Checks:
- Frontend: 224 Vitest tests and 11 Playwright tests pass. Playwright checks that Chrome makes a real thumbnail within the limits.
- Real local API, with test analyses inserted directly because analysis needs OpenAI: every history endpoint, the thumbnail bytes round trip, and the deletion cascade. The built web app driven against it: Home's recent scenes, the list thumbnail, the analysis screen, note, Save, star, feedback, the Favourites filter and delete all.
- Not checked against the real API: uploading a frame with a thumbnail, which needs an OpenAI call. `SceneAnalysisIT` covers it with the provider mocked, and Playwright covers the request the browser sends.

## 12. Step 7c as built

- **Picker:** the analysis screen offers Compare once a scene has two saved settings. Two selects default to the newest two (older as A), and choosing the same one twice is refused.
- **Compare screen (`/history/compare?a=…&b=…`):** a table of setting, A and B with these rows:
  - camera, lens, focal length and metered exposure;
  - every setting in the results screen's order, showing its value and its status when that isn't a plain value;
  - slowest shutter speed, the blur target and the warnings.

  A row that differs is tinted and labelled "Differs" in words. The screen counts the differences, has a "Show only differences" filter, and notes when the two were saved with different engine versions. Saved settings from different scenes, or the same one twice, are refused.
- **What is compared:** the logic is a pure function, `features/history/compare.ts`, that compares what the engine returned and recalculates nothing. Explanations aren't compared; each column links to its saved settings for those.

Checks:
- `compare.test.ts` (5) and `compare-screen.test.tsx` (5) pass, plus two picker tests on the analysis screen. All 237 Vitest tests and 12 Playwright tests pass.
- Built app against the real local API, at a 390 px phone width: Balanced and Bokeh saved for the same test analysis with the generic APS-C kit zoom showed two differences, aperture (f/8 against f/5.6) and ISO (200–800 against 200–400). The page didn't scroll sideways.

