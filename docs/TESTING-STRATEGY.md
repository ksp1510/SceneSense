# SceneSense Testing Strategy

The full strategy for AI evaluation, device testing and expert review is in [TDD §16](TDD.md#16-testing-strategy). This document covers what exists and how to run it.

## How to run

| Suite | Command | Needs |
|---|---|---|
| Backend unit (`*Test`) | `cd backend && ./mvnw test` | Nothing |
| Backend integration (`*IT`) | `cd backend && ./mvnw verify` | Docker (Testcontainers `mongo:8.0`), **or** `SCENESENSE_TEST_MONGODB_URI` pointing at a disposable MongoDB |
| Frontend | `cd frontend && npm test` | Nothing (MSW mocks the API) |
| Browser end-to-end | `cd frontend && npm run build && npm run e2e` (or `make test-e2e`) | Playwright Chromium (`npx playwright install chromium`), or an installed Chrome with `PLAYWRIGHT_CHANNEL=chrome` |
| Static checks | `make lint` | Spotless, ESLint, `tsc --noEmit`, Prettier |
| Everything | `make test` | As above |

CI (`.github/workflows/ci.yml`) runs all suites and the frontend production build on every push to `main` and every pull request.

**Rule:** a suite that could not run in an environment is reported as *not run*, never as passing.

`SCENESENSE_TEST_MONGODB_URI` exists for machines without Docker. The integration tests clear the `users`, `refresh_tokens`, `scene_analyses` and `ai_usage` collections of the `scenesense_test` database, so never point it at a database whose data matters. With a local MongoDB on the default port: `SCENESENSE_TEST_MONGODB_URI='mongodb://localhost:27017/?directConnection=true' ./mvnw verify`.

The integration tests load the example catalogue in `src/test/resources/photography/catalogue-fixture/` (`application-test.yaml`). Its entries are test data with example.com sources, not real products.

## Backend

### Unit tests

| Class | Covers |
|---|---|
| `PasswordPolicyTest` | Length counted in code points; guessable values; repeated characters |
| `EmailAddressesTest` | Trimming, NFC, locale-independent lower-casing |
| `JwtTokensTest` | Claims and header; expiry distinguished from other failures (fixed clock); clock skew; wrong key; PEM loading; wrong curve; malformed PEM; missing keys stop startup |
| `InMemoryRateLimiterTest` | Capacity, `Retry-After`, independent keys, disabled mode |
| `ProductionSafetyCheckTest` | `prod` refuses development settings, a missing OpenAI key or model, and a non-HTTPS OpenAI URL |
| `SceneFactsSchemaTest` | The JSON Schema matches `SceneFacts` exactly; every object is strict (closed, fully required); no camera-setting fields |
| `ImageValidatorTest` | JPEG sniffed from bytes, not the declared type; size and dimension limits at and beyond the edges; garbage and truncated JPEGs refused |
| `OpenAiResponsesClientTest` | Against a real local HTTP server: bearer header; 429 retried with `Retry-After`; `insufficient_quota` not retried; 5xx retried up to the limit; 400 and 401 mapped; non-JSON error bodies; read timeout not retried; connection failures retried; back-off bounds |
| `OpenAiSceneAnalysisProviderTest` | Whitespace padding trimmed instead of failing; text still too long after trimming fails with its lengths, not its text, in the message; request shape (strict `json_schema`, `store: false`, data URL, detail, optional reasoning, delimited description); usage and cost; reasoning items skipped; refusal, incomplete, failed status, no text; unknown fields and enums, missing fields, blank or runaway text, too many items; client failure mapping |
| `SceneAnalysisServiceTest` | Stored fields and versions; usage recorded for success and every failure, but not for unconfigured analysis; error-code mapping without internal messages; description trimming and code-point length; validation and rate limit before any AI call; a failed usage write doesn't fail the analysis |
| `GuideParserTest` | Guide front matter, sections, tags, paragraphs, wrapped bullets; refuses markup, links, unknown tags and values, other heading levels, text outside a section, empty sections and bad front matter, with file and line |
| `KnowledgeLibraryTest` | The test guides load; ingestion refused without permission; a guide's own source must be ingestable; unknown topics and sources, duplicate slugs, anchors and sources |
| `KnowledgeDataTest` | The shipped index and guides: the 15 PRD topics, each with a guide; every guide cites at least one linked, unstored reference; only permitted sources ingested; the Handbook not ingested until supplied |
| `RetrievalEvaluationTest` | Keyword recall@3 of the shipped guides on 42 evaluation questions, with a floor (0.85; 0.90 measured); prints the misses |
| `ChunkerTest` | One passage per section; long sections split between blocks only; stable ids and hashes |
| `InMemoryKnowledgeRetrieverTest` | Keyword matching with stemming and stopwords; semantic matching; fusion ranks agreement first; draft and topic filters; weak or mismatched vectors skipped; limit |
| `OpenAiAnswerProviderTest` | Canned replies (mock data): an answer with citations, tidied whitespace and cost; labels past the passages left out; not covered; refusal, incomplete (with its usage), odd status, no text; output outside the schema (not JSON, missing or extra fields, unknown status or label, blank, too many paragraphs or citations); over-length text reported by length only; client failures; a strict request with `store: false`, and the question and passages delimited so neither can close its tag; answer settings borrow the scene model's prices only when they use its model |
| `AtlasKnowledgeRetrieverTest` | Atlas pipelines: vector search with draft and topic filters, the similarity floor converted to Atlas's score, vectors left out; text search with the heading boost and filters; reciprocal-rank fusion and limit; memory answers when Atlas fails; index definitions take the configured names and vector length. `KnowledgeAtlasFallbackIT`: with `atlas` selected on a MongoDB without Atlas Search, the app starts and searches are answered from memory. Atlas itself was checked by hand (PHASE-6-PLAN step 6d) |
| `LearnMoreLinkerTest` | Learn more choices on the shipped guides: the intent, scene and challenges decide; nothing that matches nothing; genre guides only for their scenes or the intent; every setting gets a link; deterministic; drafts left out when hidden |
| `KnowledgeIndexTest` | Startup without MongoDB doesn't fail; the next search loads |
| `OpenAiEmbeddingProviderTest` | Against a local HTTP server (mock replies): vectors in input order, usage and cost; malformed replies refused; failures passed on after retries; query embeddings time out quickly without retrying |
| `OpenAiPropertiesTest` | Blank values; key requires model; `toString` never shows the key; cost estimation |
| `ExposureMathTest` | EV₁₀₀ anchors (f/1, 1 s, ISO 100 = 0; f/8, 1/125 s ≈ 12.97); one stop per doubling of each factor; third-stop indices for aperture, shutter and ISO; every nominal label within 12% of its exact value; rounding direction; units |
| `PhotographyDataLoaderTest` | Balanced is the default with the spec's weights; Maximum sharpness is stricter; all nine intents are configured, and a catalogue without one refuses it; heuristics cover every motion level and scene; unknown fields, bad weights, missing files, no default and duplicates are rejected |
| `PhotographyEngineTest` | The TDD §6.3 example; shutter speed never invented without a meter reading; shutter floor; compensation as a direction; explanations match the chosen value; Maximum sharpness against Balanced (sweet spot, diffraction cap, base ISO, stricter floor, tripod, still respects motion); Balanced adapting to landscape, portrait and bird in flight; uncertain movement; variable-aperture zooms; stabilisation; subject limits on a tripod (still person, star trails); unusable frames; determinism. Mock equipment only |
| `GenericEquipmentTest` | The generic equipment data loads strictly: six profiles, all `GENERIC`, every camera at the conservative floor; a profile must be marked generic; every profile's recommendation carries `GENERIC_PROFILE` evidence and the generic notice, never `EQUIPMENT_SPEC`; mixed user and generic equipment shows both; only manufacturer data maps to `EQUIPMENT_SPEC` |
| `EngineEdgeCasesTest` | A sweep of over 50,000 runs: every scene category and subject, all nine intents, four meter readings (none, normal, very dark, very bright) on the generic profiles and on unusual user-entered equipment at the API's limits (a 1-inch body whose diffraction cap is wider than the lens, crop factor 6, ISO 25–819200, 3600 s–1/64000 s, f/0.7–f/64, a 2000 mm lens, a prime stopping down only to f/2, a 1/30 s body). Nothing throws, every fixed aperture, shutter speed and ISO is within the equipment's limits, and there's never a shutter number without a meter reading |
| `IntentBehaviourTest` | Each intent's defining behaviour ([CREATIVE-INTENTS §4](CREATIVE-INTENTS.md)): Natural landscape f/8 on APS-C and f/11 on full frame at base ISO; Portrait f/2.8 for one person, f/5.6 for a group, never wider than the lens; Low light and Bokeh wide open, Low light with more ISO than Balanced; Bokeh keeps its aperture with an ND filter in bright light, and warns without a meter reading; Freeze motion one stop faster in shutter priority; Wildlife wide open with animal detection and assumed movement; Motion blur's target without a shutter number, hand-held panning and long night lights, narrower aperture then ND in daylight; a notice whenever the scene doesn't fit |
| `MeterLoopTest` | Worked meter readings (sunny, dim, too bright, birds in good, dull and very dull light, a still person indoors, the night sky); tripod at base ISO when only shake limits; ranked alternatives a stop apart, never past the diffraction cap for Maximum sharpness; an invariant sweep of 1,656 combinations: values within equipment limits, metered exposure kept exactly, any shutter speed below the floor or the subject's own limit warned about |
| `TrustedProxyFilterTest` | Client IP from the proxy header: first address, IPv4 and IPv6 literals; host names and malformed values ignored; the secret must be 32+ characters and is never shown |
| `CatalogueTest` | The example catalogue (test data): only verified entries offered unless switched on; retired entries resolve but aren't offered; an unverified mount hides its bodies and lenses; built-in lenses only with their camera; compatibility (full-frame lens on APS-C, documented crop mode, none without it, compacts); validation rejects uncited or unlisted sources, non-https URLs, verified entries without who and when, unknown mounts and coverages, duplicate ids, built-in lens mistakes, needless crop modes, missing and unknown fields; the real catalogue files load |
| `ManufacturerNamesTest` | Manufacturer names on the example catalogue: the maker's name with its source; a body's own name wins; none for a term left out, a mode the body's entry doesn't state, an unknown or hidden body, or an unknown term; unverified names hidden unless unverified entries are shown; validation rejects blank or over-long names, uncited or unlisted sources, unknown terms, a manufacturer listed twice, and body names for unknown bodies, unsupported modes or twice over; the shipped names file loads |
| `CatalogueMapperTest` | Catalogue entries in the engine: a verified pairing gives `EQUIPMENT_SPEC`; unstated values come from the generic floor with a notice naming them, plus `GENERIC_PROFILE` evidence only when an ISO or shutter limit is filled; an unverified lens makes the pairing unverified, never `EQUIPMENT_SPEC`; crop mode uses the cropped format; built-in lenses; the electronic shutter mentioned only when the mechanical one falls short; every pairing × every intent × four meter readings × three subjects within limits, no shutter number without a meter reading; a catalogue body with the user's own lens keeps the body's values and format, never crops, and refuses a lens without the body's mount or a body with a built-in lens |
| `EquipmentInputTest` | A recommendation names its equipment exactly one way: each source alone accepted; none, two, half a source (camera without lens, `cameraId` without `lensId`) or a `lensIndex` without a saved kit rejected |
| `SceneFactsAdapterTest` | Uncertain movement planned one level faster; unknown movement planned as slow; a repeated challenge tolerated |

### Integration tests (full application + MongoDB, MockMvc)

| Class | Covers |
|---|---|
| `AuthFlowIT` | Register → login → me → refresh → logout; cookie attributes; replayed refresh token revokes the family; tokens stored as hashes; duplicate registration indistinguishable and harmless; Argon2id; one error for wrong password and unknown email; disabled accounts; input validation |
| `RateLimitIT` | Login per-email limit returns 429 with `Retry-After` |
| `RegistrationDisabledIT` | `SCENESENSE_REGISTRATION_ENABLED=false` |
| `ErrorResponsesIT` | Problem-detail shape for 401 (missing, expired, wrong issuer, garbage), 403, 404, 400 validation, 400 malformed JSON, 413, 500 (no internals); `X-Request-Id` echo; security headers |
| `HealthIT` | Liveness and readiness UP; details hidden; build info; non-public actuator endpoints need authentication; required indexes exist, including saved equipment's unique nickname and partial unique default |
| `ReadinessWithoutDatabaseIT` | MongoDB unreachable → readiness 503, liveness 200 |
| `SceneAnalysisIT` | Provider mocked: 201 with `Location`; stored analysis and usage record; provider internals not returned; owner-only reads; authentication; invalid uploads never reach the provider; every provider failure → its documented code and a usage record Thumbnails: kept only with `keepThumbnail=true`; refused without consent, consent without a thumbnail, oversize and non-JPEG, all before the model is called. |
| `TrustedProxyIT` | With `PROXY_SHARED_SECRET` set: `/api` refused without or with a wrong secret (403); health open; per-IP rate limits keyed by the forwarded client address, so visitors behind one proxy are independent |
| `CatalogueIT` | Against the example catalogue, unverified entries off: sign-in required; seven manufacturers; filters and search; a body's values with their sources, unstated values null, who verified not exposed; unverified and unknown ids 404; lenses for a body with crop mode, built-in lens for a compact; bad `cameraId`, overlong `q` and unknown enum rejected |
| `CatalogueUnverifiedIT` | With `show-unverified` on: unverified bodies and lenses offered, marked `UNVERIFIED` |
| `EquipmentIT` | Saved kits against the example catalogue, unverified entries off: sign-in required; a kit read back can be saved unchanged, with no validation fields in the JSON or the database; the database refuses a second default or a duplicate nickname; create with `Location`, each part described (source, crop mode, user-entered values); the first kit is the default and at most one is; replace keeps `createdAt` and the default; delete is permanent; another user's kit 404 on every method and in recommendations; every lens checked against the camera (built-in lens elsewhere, other lens on a compact, catalogue lens on a described camera, unknown camera, unverified lens, duplicate lens); malformed kits; nicknames unique per user ignoring case; kit and lens limits; recommendations by saved kit (any lens, default first lens, crop notice, bad position, unknown kit) and by catalogue pair (`EQUIPMENT_SPEC`, a lens that doesn't fit, half or mixed sources); a kit whose entry isn't offered loads with that part unavailable and can't be used |
| `EquipmentRateLimitIT` | Per-user write allowance: 429 with `Retry-After` once spent; reads not limited; users independent |
| `EquipmentUnverifiedIT` | With `show-unverified` on: a kit can use an unverified lens, shown and recommended as `MANUFACTURER_UNVERIFIED` with the `UNVERIFIED_EQUIPMENT` notice |
| `RecommendationIT` | `POST /recommendations` with a generic profile (no shutter number without a meter reading, generic evidence and notice) and with user-entered gear plus a meter reading (exact shutter, EV₁₀₀ 14); another user's analysis 404; field errors for missing, mixed or inconsistent equipment, an unknown profile and a focal length outside the lens; sign-in required; all nine intents and the generic profiles listed |
| `SceneAnalysisRateLimitIT` | Per-user hourly allowance; users are independent |
| `SceneAnalysisNotConfiguredIT` | No API key → 503 `ANALYSIS_UNAVAILABLE`, no usage record |
| `HistoryIT` | Listing newest first with cursor paging, other users' analyses excluded, bad cursor and limit refused; favourites filter and saved/starred counts; notes (trimmed, limit, clearing) and the detail with saved summaries; every history endpoint 404 for another user; saving stores the engine's own response (identical to `POST /recommendations`) and the request with no extra fields; feedback validation (empty, `WORKED` with a problem, unknown outcome, long comment) and replacement; deleting an analysis removes its saved recommendations and unlinks its cost record; deleting one saved recommendation; delete-all needs `confirm=all` and touches only the caller; thumbnail served privately and removable |
| `HistoryLimitsIT` | 409 past the per-scene saved limit; 429 past the write allowance; deletion still allowed |
| `KnowledgeIT` | Against the mock test guides with the embedding provider mocked: sign-in required; topics in order with drafts labelled; a guide's sections, tags and sources, unknown guide 404; sources and licence; search validation (length, unknown topic); keyword-only mode without embeddings and no usage record; semantic matches, topic filter and `EMBEDDING` usage records (ingestion without a user, queries with one); fallback to keywords when the query can't be embedded; related reading for the user's own scene only (404 for another user's), default intent, unknown intent and missing id refused |
| `KnowledgeAskIT` | Ask with the provider mocked (mock answers): sign-in and question checks; an answer with numbered citations, uncited paragraphs dropped, a usage record without the question; a cited draft flagged; no passages → not covered with no model call; the model's not covered or uncited answers → not covered; timeout, refusal, invalid and unavailable mapped and recorded; 503 without a provider. `KnowledgeLimitsIT` adds the ask allowance and no draft passages sent when drafts are hidden |
| `KnowledgeLimitsIT` | Search allowance: 429 with `Retry-After`, reading guides not limited; drafts hidden when `show-drafts` is off |
| `KnowledgeIngestorIT` | Ingestion against MongoDB: embeds once and is idempotent; changed text re-embedded, tag or status change keeps the vector; removed sections deleted; a new model re-embeds; a failed batch leaves the rest for the next run; no vectors when embeddings are off |
| `SceneAnalysisUploadLimitIT` | Real Tomcat on a random port: an upload over the multipart limit → 413 problem detail |

No test calls OpenAI: `application-test.yaml` blanks the key even if one is exported in the shell.

## Frontend (Vitest, Testing Library, MSW)

| File | Covers |
|---|---|
| `lib/api/errors.test.ts` | Problem-detail parsing; `Retry-After`; non-JSON 5xx; non-problem JSON |
| `lib/api/client.test.ts` | Bearer header; **one refresh for concurrent expired requests**, then retries; session ends when refresh fails; no refresh for 403; network errors; schema mismatch |
| `features/auth/return-to.test.ts` | Open-redirect protection |
| `features/auth/components/login-form.test.tsx` | Client validation; sign-in and return; token not persisted to storage; off-site `returnTo` ignored; invalid credentials; rate-limit message |
| `features/auth/components/register-form.test.tsx` | Password rules; register then sign in; server field errors on fields; existing-account case |
| `features/auth/components/auth-guard.test.tsx` | Session restore from cookie; in-memory token; redirect with `returnTo`; unreachable API offers retry rather than signing out |
| `components/layout/app-shell.test.tsx` | Five destinations in both layouts; current section marked |
| `features/camera/camera-errors.test.ts` | Browser error names → error kinds; insecure context; missing MediaDevices; which errors offer a retry |
| `features/camera/capture.test.ts` | Scaling (never upscales, both orientations); JPEG quality steps; too-large and wrong-format refusals; no-frame; canvas released; `makeThumbnail`: 320 px, quality lowered until ≤ 40 KB, gives up (null) rather than send what the API would refuse |
| `features/camera/use-camera.test.ts` | No camera until started; rear camera, no audio; denial; insecure context; tracks stopped on stop, unmount, page hide and a late-arriving stream; device-ended track; switch stops old stream first; torch on, refused, absent |
| `features/analysis/schemas.test.ts` | Zod schema matches the backend's `scene-facts.v1.schema.json` field for field and enum value for value (read from disk); other schema versions refused; description limit in code points after trimming |
| `features/analysis/analysis-errors.test.ts` | Each analysis error code → title, message, retry or retake-only, wait time; `formatWait` |
| `features/analysis/api.test.ts` | Multipart upload with the bearer token and no JSON content type; JPEG bytes intact; blank description left out; problem details → `ApiError`; unknown response shape refused; abort |
| `features/analysis/components/scene-results.test.tsx` | Readouts for scene, subject, lighting, movement, challenges; confidence labels, low shown as uncertain; seen, assumed and unknown kept apart; the camera-settings panel with no values until asked; unusable-frame warning; description; actions |
| `features/recommendations/equipment.test.ts`, `forms.test.ts`, `api.test.ts` | Own-gear form pre-filled from a generic profile, field errors for inconsistent values, conversion to the API shape and back; equipment choice as request, focal range, storage (an unreadable stored value counts as none); focal length and meter reading parsing; JSON request with the token, schema rejection |
| `features/recommendations/components/recommendation-panel.test.tsx` | Equipment chosen first, default intent in the intent dropdown with its description, another intent sent when chosen; settings with status and evidence badges, no number for shutter speed before metering, shutter floor, assumptions; the meter reading sent for exact settings; focal length checked against the lens, none for a prime; API errors With saved equipment: the maker's own name for a setting with its source link and an unverified badge, none on other settings; the default kit used with its lens's focal range and source line, another lens of the kit, only usable lenses offered, a saved kit that's gone forgotten with the error shown.; Save sends the request that produced the settings and links to them; the server's 409 reason shows |
| `features/history/components/history-screen.test.tsx` | Newest first with note, saved and starred counts; Load more with the cursor; Favourites filter; empty state; delete all only after a confirmation naming the count; load error |
| `features/history/components/analysis-screen.test.tsx` | Facts, note and saved settings with star and feedback marks; note saved trimmed, length checked before sending; thumbnail shown and deleted; deleting names what goes, then returns to History; not-found message; Compare offered from two saved settings, refused for the same one twice |
| `features/history/components/saved-screen.test.tsx` | Snapshot with when and for which equipment; "settings may differ" only when the engine changed; star and unstar; "It worked" stands alone; comment limit before sending; earlier feedback shown; delete returns to the analysis |
| `features/history/components/recent-analyses.test.tsx` | Home's three latest scenes; nothing before the first |
| `features/history/compare.test.ts` | Identical recommendations show no differences; a changed value or status is marked; results-screen order kept; equipment, focal length and meter reading compared; a setting only one has; rows neither has dropped |
| `features/history/components/compare-screen.test.tsx` | Side by side with differences counted and marked in words; only-differences filter; different engine versions noted; different scenes refused; missing saved settings |
| `features/history/captured-responses.test.ts` | Real list, detail and saved-recommendation responses parse |
| `features/equipment/logic.test.ts` | Server values normalised; which equipment the results screen uses (remembered, default kit's first usable lens, none); picker values; stale saved choices recognised; draft problems in order; requests built (catalogue ids, a described camera with its lens); a saved kit round-trips through a draft; save errors placed on the name, a part or the form; when the move offer shows, and the kit it saves |
| `features/equipment/captured-responses.test.ts` | Real catalogue, kit and saved-kit recommendation responses (`src/test/captured/`) against the schemas, including user-entered values with omitted fields and the maker's name for the shooting mode |
| `features/equipment/components/kit-editor.test.tsx` | Catalogue body with badge and source link; lenses that fit, crop note, lens sources; a lens that isn't listed, validated; name required before sending; the request; a compact's built-in lens chosen for the user; empty catalogue message and own gear instead; duplicate name on the name field, kit limit for the form; editing a saved kit sends `PUT` |
| `features/equipment/components/my-equipment.test.tsx` | Kits with each part's source and Edit link; inline delete confirmation naming the kit, Keep it sends nothing; Make default; an unavailable part; empty and failed lists. Move offer: saves the browser's gear as the default kit and switches to it; Not now remembered, browser gear kept; not offered when kits exist |
| `features/recommendations/captured-responses.test.ts` | Real backend responses (`src/test/captured/`, captured from a local API) against the web app's Zod schemas: four recommendations (generic and own gear, with and without a meter reading, one with warnings and alternatives), intents and generic profiles |
| `features/camera/scene-analyzer-analysis.test.tsx` | Nothing sent before Analyze; description sent; length checked before sending; failure keeps the frame and Try again resends the same frame and description; refused → retake only; rate-limit wait; Cancel, Discard and unmount abort the upload; Done drops the frame; thumbnail only when ticked, none (and no `keepThumbnail`) when it can't be made, with a notice; deleting the new analysis from history leaves the results |
| `features/camera/scene-analyzer.test.tsx` | Start panel; full-screen view, indicator, grid, focus; grid toggle; switch and torch only where supported; close and Escape stop the camera; capture → review with an Analyze button and nothing sent; retake and discard; capture error; blocked and HTTPS messages |
| `features/learn/*.test.ts(x)` | Learn: topics with draft labels, search submit and the address, keyword-only note, empty and limited searches, a one-letter search refused without a request; a guide's sections, contents, draft notice and sources, missing guide; Learn more links in a setting card; related reading shown, and nothing when empty; captured real knowledge responses and a recommendation with `learnMore` parse; Ask: a cited answer (mock data) with source links and the draft notice, not covered with a search link, a short question refused without a request, the 503 and 429 messages, the button disabled while waiting |

The camera tests use `src/test/fake-media.ts`, a stand-in for the MediaDevices API, which jsdom lacks.

## Browser end-to-end (Playwright)

The tests run in Chromium emulating a Pixel 7. Chromium's fake camera streams a test pattern, so the real `getUserMedia`, video playback, canvas and JPEG encoding all run. The API is mocked with `page.route` (`e2e/support/session.ts`), so no backend is needed.

| Spec | Covers |
|---|---|
| `e2e/analysis.spec.ts` | Capture → Analyze → results: one multipart upload carrying the real canvas JPEG (checked by its signature), the description and the bearer token; camera off; Done returns to the start. A 503 shows its message and wait, keeps the frame, and Try again succeeds |
| `e2e/history.spec.ts` | Thumbnail made by the real browser only when ticked: a JPEG part ≤ 40 KB, 320 px on the long edge, with `keepThumbnail=true`; the next frame starts unticked. History → analysis → saved settings from captured responses; star, feedback (request bodies checked), delete back to the analysis. Compare from the analysis screen: one difference marked, only-differences filter |
| `e2e/learn.spec.ts` | Ask: the captured 503 when no key is set, then a real captured answer whose cited section opens the guide there; the question goes only in the request body. From captured real responses: Learn lists 15 topics with draft labels; a search keeps the query in the address and shows the keyword-only note; a guide opens and its contents link scrolls the section into view; a setting's Learn more link on saved settings opens the guide at that section; related reading shows |
| `e2e/equipment.spec.ts` | Onboarding after registration: a catalogue body (Unverified badge, source link) and a lens that fits, saved with the exact request; then the Analyzer uses the new default kit, and the request names the saved kit (captured real responses as mock data) |
| `e2e/camera.spec.ts` | Live preview plays; capture produces a decodable JPEG ≤ 1536 px and stops the camera; retake; close stops every track; client-side navigation away stops the camera; page hide pauses it; blocked camera message |

Track checks inspect the real `MediaStreamTrack.readyState` of every stream the page opened, so a hidden but still-running camera fails the test.

## Not yet covered

- **Playwright locally:** the suite needs Playwright's Chromium (`npx playwright install chromium`), or `PLAYWRIGHT_CHANNEL=chrome` to use an installed Chrome.
- **Proxy timeout:** checked by hand (a 35 s stub through the dev proxy succeeds); not automated.

- **Real OpenAI responses:** the client and provider are tested against stubs. Run one analysis with a real key before relying on Phase 3, and add an evaluation set of real frames (Phase 8).

- **Cross-tab refresh:** serialised with the Web Locks API, but not tested automatically, because jsdom has no `navigator.locks`.
- **Real phones:** iOS Safari and Android Chrome camera behaviour (orientation, multiple lenses, torch, OS indicators) can only be checked on devices. See the checklist in [PHASE-2-PLAN §4](PHASE-2-PLAN.md#4-device-test-checklist-owner).
- **WebKit and Firefox:** not run by Playwright, because they have no fake camera that works in CI.
- **Container image builds:** run in CI once a Docker build job is added (Phase 1b).
