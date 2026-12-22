# Changelog

All notable changes to SceneSense. Format: [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

### Added: Phase 6 step 6d, Atlas Vector Search

- `KNOWLEDGE_RETRIEVER=atlas`: Learning Centre search runs in Atlas (`$vectorSearch` plus `$search`, fused as before). The API creates the two search indexes at startup when they're missing, and searches fall back to memory while they build. Checked against Atlas: the same recall@3 (0.98) as in memory. Memory stays the default.

### Added: Phase 6 step 6e, Ask SceneSense

- Ask SceneSense (`/learn/ask`, `POST /knowledge/ask`): a question answered by AI from the guides only, with every paragraph citing the sections it comes from. It says so when the guides don't cover a question, and flags answers based on guides not yet reviewed. 20 questions per user per hour; questions are not stored; every call's tokens and cost are recorded. Checked with real OpenAI calls; semantic search recall@3 measured at 0.98 on the evaluation set.

### Added: Phase 6 step 6c, Learning Centre and links

- Learn: search the guides (keyword-only searches say so), topic cards, and each guide with its contents, draft label and sources. Searches can be shared through the address.
- "Learn more" under every recommended setting: up to two guide sections chosen from the guides' tags for the setting, intent, scene and challenges (`learnMore` in the recommendation API).
- Related reading: up to three guide sections for the scene and intent on the results and saved-settings screens (`GET /knowledge/related`).

### Added: Phase 6 step 6b, guides

- 15 guides, one per Learning Centre topic: exposure triangle, aperture, shutter speed, ISO, focus, metering, white balance, composition, lighting, landscape, portrait, wildlife, night, macro and workflows. All are drafts, labelled "Not yet reviewed", until the owner reviews them ([KNOWLEDGE-REVIEW-CHECKLIST](docs/KNOWLEDGE-REVIEW-CHECKLIST.md)).
- 20 public references, each checked against the facts the guides take from it, cited and linked but not stored.
- A retrieval evaluation set of 42 questions; keyword search finds the right section in the top three for 38.

### Added: Phase 6 step 6a, knowledge base (backend)

- Source registry with licences: only sources SceneSense owns or has permission for are stored and searched; manuals are linked only. The Handbook is registered with permission but not ingested until its file is supplied.
- Guides as Markdown files with front matter and tagged sections, checked strictly at startup and by a build test. Drafts are labelled "Not yet reviewed" and can be hidden (`KNOWLEDGE_SHOW_DRAFTS`). No guides ship yet (step 6b).
- Startup ingestion into the new `knowledge_chunks` collection: one passage per section, embedded with OpenAI only when its text changes (`OPENAI_EMBEDDING_MODEL`); costs recorded in `ai_usage` as `EMBEDDING`.
- Search by meaning and by words, fused, held in memory (ADR-0010); keyword-only when embeddings aren't available, and said so.
- `GET /knowledge/topics`, `/knowledge/guides/{slug}`, `/knowledge/search` (rate-limited: `KNOWLEDGE_SEARCH_PER_USER_PER_HOUR`) and `/knowledge/sources/{id}`.

### Added: Phase 7 step 7c, compare saved settings

- Compare two saved settings of one scene side by side, setting by setting, with the differences marked, counted and filterable. Offered on the analysis screen once a scene has two saved settings.

### Added: Phase 7 step 7b, history screens

- History: your analyses newest first, with thumbnails, notes and saved and starred counts; Favourites; Load more; delete all after a confirmation naming the count.
- An analysis from history: the scene facts, a note, its saved settings, settings again, and deleting the thumbnail or the analysis.
- Saved settings: the recommendation exactly as saved, with when and for which equipment, a star, "How did it turn out?" feedback, and delete. A notice appears when the settings engine has changed since (`currentEngineVersion` in the API).
- "Save these settings" under every recommendation.
- Analyzer: "Keep a small thumbnail in my history", unticked for every frame; the thumbnail is made in the browser. After analysis: "Saved to your history", with Delete.
- Home: your three most recent scenes.

### Added: Phase 7 step 7a, history (backend)

- `GET /scene-analyses`: the user's analyses, newest first, with cursor paging, a favourites filter and saved counts. `GET /scene-analyses/{id}` adds the note, whether a thumbnail was kept and the saved recommendations.
- Notes on an analysis; a thumbnail kept only when the user chooses to (`keepThumbnail`), served privately and removable.
- Saved recommendations: the server runs the engine and stores the request and response as shown; favourites; feedback (FR-09 outcomes, stored for review only).
- Deletion: one analysis with everything attached, one saved recommendation, or all history; cost records are kept but unlinked. Deletion is never rate-limited.
- New collection `saved_recommendations`; `HISTORY_RATE_LIMIT_WRITES_PER_USER_PER_HOUR`.

### Added: Phase 4 step 4, manufacturer names

- A recommendation for a catalogue camera shows the maker's own name for the shooting mode, focus mode and metering mode ("On your camera: Av"), with its source. Generic and user-entered cameras keep the neutral terms.
- **Catalogue:** `manufacturers.v1.json`, validated at startup, with names for the seven manufacturers drafted from manufacturer pages and all unverified, so production shows none until they are verified.
- **API:** each setting in a recommendation has `manufacturerTerm`.

### Added: Phase 4 step 3b, equipment screens

- **Add equipment** after registration (skippable) and from Profile and Home: manufacturer, camera and the lenses that fit it from the catalogue, each with its Verified or Unverified badge and source links, or the user's own camera and lens, and a lens the catalogue doesn't list. Says so when the catalogue has nothing yet.
- **Profile → My equipment:** kits with where each part's values come from, edit, make default, and delete after an inline confirmation. Replaces the browser-only equipment settings.
- **Results screen picker:** a lens of a saved kit, the gear on this device, or a generic profile; the default kit is used until another is chosen, and a kit removed elsewhere is forgotten.
- **Moving browser gear:** an offer to save the camera and lens entered on this device to the account.
- **API:** kit lenses include their focal range.

### Added: Phase 4 step 3a, saved equipment (backend)

- **Saved kits** ([PHASE-4-PLAN §14](docs/PHASE-4-PLAN.md#14-step-3-plan-saved-equipment-approved-2026-12-18)): a `user_equipment` collection and `/equipment` (list, create, read, replace, delete, set default). A kit is one camera and 1–10 lenses, each a catalogue entry or values the user enters; catalogue parts are stored by id. Lenses are checked against the camera; nicknames are unique per user; at most 10 kits and one default per user (backed by unique indexes); another user's kit is 404; writes have a per-user hourly allowance.
- **Recommendations by saved kit or catalogue id:** `equipment` also takes `{ savedEquipmentId, lensIndex }` or `{ cameraId, lensId }`, and the response says which was used. A catalogue body can be used with a lens the user describes.
- **Unverified entries** stay where they're shown (local review): a kit saved with one there still loads elsewhere, with that part unavailable.

### Added: Phase 4 step 2, first catalogue entries (unverified)

- **First catalogue entries**, drafted from Canon USA's pages and spec sheet read in the browser, all `UNVERIFIED` and so not offered in production: the Canon RF mount, the EOS R50 and the RF-S18-45mm F4.5-6.3 IS STM. Each entry's notes list what the owner should check, including a contradiction in Canon's R50 sheet and a minimum-aperture difference between two Canon sources ([PHASE-4-PLAN §13](docs/PHASE-4-PLAN.md#13-step-2-progress)).
- **Canon entries (unverified):** EOS R6 Mark II, EOS 90D, RF24-105mm F4-7.1 IS STM, EF-S18-135mm f/3.5-5.6 IS USM and the EF mount; the RF mount now accepts full-frame lenses.
- **Sony entries (unverified):** the E mount, ZV-E10 II, α6700, α7 IV, RX10 IV and two E-mount kit lenses, from Sony USA's support spec pages and Sony's help guides.
- **Ricoh entries (unverified):** the PENTAX K mount, GR III, GR IIIx, PENTAX K-3 Mark III and the HD PENTAX-DA★16-50mm, from Ricoh Imaging's spec pages.
- **OM System entries (unverified):** the OM-1 Mark II, OM-5 Mark II and M.Zuiko Digital ED 12-40mm F2.8 PRO II. The OM-5 Mark II replaces the OM-5 in the model list, whose sources could not be read.
- **Panasonic entries (unverified):** the Micro Four Thirds and L mounts, LUMIX G9II, S5II, FZ1000 II and two kit lenses, from Panasonic North America's spec sheets (and Panasonic Japan for the FZ1000 II).
- **Fujifilm entries (unverified):** the X mount, X-S20, X-T5, X100VI and the XF18-55mmF2.8-4 R LM OIS, from Fujifilm's global spec pages.
- **Nikon entries (unverified):** the Z and F mounts, Z50II, Z6III, D7500 and three kit lenses, from Nikon's online manuals and product pages. Extended ISO values may now reach 3,280,000.
- **Electronic-only shutters:** `shutter.electronicSlowestSeconds` is added; a body with no mechanical shutter is planned with its electronic range, and the recommendation says every shot uses the electronic shutter (`ELECTRONIC_SHUTTER_ONLY`).
- **Lens minimum aperture per end:** `minimumAperture` is now its own group with a value at each end of the zoom and its own source. The engine uses the narrowest aperture available at every focal length.
- **Tests:** the real catalogue is checked to contain no test data, to offer only verified entries in production, to give every body a lens, and to explain what to check on every unverified entry. The sweep over every pairing and intent now includes the real catalogue.

### Added: Phase 4 step 1 (camera and lens catalogue foundation)

- **Catalogue as versioned files** ([ADR-0009](docs/adr/0009-catalogue-in-repo-files.md), [PHASE-4-PLAN](docs/PHASE-4-PLAN.md)): bodies, lenses and mounts under `photography/catalogue/`, loaded strictly at startup. Each value group cites a manufacturer source (URL, title, document version, region, date retrieved). Each entry is `UNVERIFIED` or `VERIFIED` (by whom and when), and can be retired. Values the manufacturer doesn't state are null, never guessed. The production catalogue is empty until the first entries are verified (step 2).
- **Compatibility:** a lens is offered only for bodies whose mount takes its coverage natively (no adapters); APS-C lenses on full-frame bodies only where the manufacturer documents the crop mode; compacts and bridge cameras with their built-in lens.
- **Into the engine:** a catalogue pairing becomes the engine's camera and lens. Only a fully verified pairing gives `EQUIPMENT_SPEC` evidence. Unverified entries give the new `UNVERIFIED_EQUIPMENT_SPEC` and an `UNVERIFIED_EQUIPMENT` notice (ADR-0005 amended). Unstated values come from the generic floor with an `EQUIPMENT_VALUES_FILLED` notice, plus `GENERIC_PROFILE` evidence when a filled value is an ISO or shutter limit. New notices `CROP_MODE` and `ELECTRONIC_SHUTTER_AVAILABLE`.
- **API:** `GET /api/v1/manufacturers`, `/cameras` (filter by manufacturer and type, search), `/cameras/{id}`, `/lenses` (optionally for a body, with crop mode), `/lenses/{id}`.
- **`CATALOGUE_SHOW_UNVERIFIED`** offers unchecked entries for local review. The `prod` profile refuses to start with it on.
- **Tests:** `CatalogueTest` (19), `CatalogueMapperTest` (8, including every pairing across all intents), `CatalogueIT` (7) and `CatalogueUnverifiedIT` (1) against an example catalogue of test data; `ProductionSafetyCheckTest` covers the new setting.

### Added: Phase 5 step 3 (the other seven creative intents)

- **All nine intents are configured:** Natural landscape, Portrait, Low light, Bokeh, Freeze motion, Wildlife and Motion blur join Balanced and Maximum sharpness, each in its own versioned file (`photography/intents/*.v1.json`). Specification and the reason for every value: [docs/CREATIVE-INTENTS.md](docs/CREATIVE-INTENTS.md). The values are provisional rules of thumb awaiting the owner's review.
- **New intent settings** (CREATIVE-INTENTS §2): aperture strategies `WIDE_OPEN` and `INTENT_TARGET` (an intent's own f-number, with larger-sensor and group variants); a motion-floor multiplier and an assumed minimum movement; preferred exposure mode, focus mode and focus areas, still limited by the camera; what to keep in too much light (`STOP_DOWN`, `KEEP_APERTURE`, `KEEP_SHUTTER`), with an ND filter strength from the meter reading; blur targets; a notice when the scene doesn't fit the intent; intent-specific advice.
- **`shutterTarget` in the recommendation response:** a blur intent's target shutter speed (panning, flowing water, night lights), shown like the shutter floor. Without a meter reading, shutter speed itself is still never a number (ADR-0005). The web app defaults it to null for an older API.
- **Intent picker is a dropdown** with the chosen intent's description, since nine radio buttons are too many on a phone.
- **Tests:** `IntentBehaviourTest` (19: each intent's defining behaviour); `EngineEdgeCasesTest` now sweeps all nine intents (over 50,000 runs) and checks there's no shutter number without a meter reading; `PhotographyDataLoaderTest` and `RecommendationIT` expect all nine; results-screen, panel and end-to-end tests updated for the dropdown.

### Added: Phase 5 step 2 (camera settings in the app)

- **Camera settings on the results screen:** after a scene analysis, choose the equipment and creative intent (Balanced or Maximum sharpness) and get the engine's settings. Each shows its status and what it's based on, with the reason, expected result, trade-offs and how to adjust it, plus the slowest safe shutter speed, alternatives, warnings and assumptions.
- **Camera-meter loop in the app:** enter what your camera meters, and shutter speed and ISO become exact values. Without it, shutter speed is never shown as a number (ADR-0005).
- **Equipment, both ways** ([PHASE-5-PLAN §6](docs/PHASE-5-PLAN.md#6-step-2-api-and-screens)):
  - six generic profiles (full frame, APS-C, Micro Four Thirds with typical lenses), with conservative floor values recorded with their reasons in `photography/equipment/generic.v1.json`;
  - your own camera and lens on Profile → My equipment, starting from a generic profile; saved in this browser.
- **API:** `POST /api/v1/recommendations`, `GET /api/v1/intents`, `GET /api/v1/equipment/generic-profiles`. Scene facts are loaded from the caller's own analysis, never sent; nothing is stored.
- **New evidence value `GENERIC_PROFILE`** (ADR-0005 amended): values limited by generic data no longer read as manufacturer specifications; a value limited by the equipment shows the source of both camera and lens.
- **Meter readings limited to the engine's scales** (f/0.8–45, 30 s–1/16000 s, ISO 25–409600), so a reading is never clipped and the exposure changed.
- **Tests:** `GenericEquipmentTest` (6), `EngineEdgeCasesTest` (a sweep of over 10,000 runs at the API's limits: nothing throws, every fixed value within the equipment), `RecommendationIT` (6); web app: equipment, forms, API, panel and equipment-screen tests (22), real backend responses checked against the schemas (7), results-screen test updated.

### Added: free deployment setup (Phase 1b)

- **Hosting on free plans** ([ADR-0008](docs/adr/0008-free-tier-hosting.md)): Vercel for the web app, Render for the API (`render.yaml`, a Docker web service), MongoDB Atlas M0 for the database. Step-by-step guide, every variable and checks: [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md).
- **Same origin kept:** `frontend/vercel.json` forwards `/api/*` to Render and adds a shared secret header. ADR-0002 (first-party refresh cookie, no CORS) holds unchanged.
- **`TrustedProxyFilter`:** when `PROXY_SHARED_SECRET` is set, `/api` requests without the secret are refused (403 `ACCESS_DENIED`), and per-IP rate limits use the visitor's address from the proxy's header (`PROXY_CLIENT_IP_HEADER`, default `x-real-ip`) instead of the proxy's. Health endpoints stay open. Off by default.
- **Free-plan settings:**
  - `OPENAI_TIMEOUT=30s` with 2 retries keeps the worst case (about 110 s) within Vercel's 120 s limit for forwarded requests.
  - JVM flags for the 512 MB instance, measured at about 225 MB after startup and under 300 MB under load.
  - The Dockerfile now takes JVM flags from an overridable `JAVA_TOOL_OPTIONS`.
- **Tests:** `TrustedProxyFilterTest` (15: IP parsing, invalid values, secret length, the secret never shown) and `TrustedProxyIT` (3: refused without the secret, health open, per-IP limits use the forwarded address).
- **README** status updated (it still said Phases 3–5 hadn't started).

### Added: Phase 5 step 1 (photography engine, backend domain code)

- **Deterministic settings engine** in `com.scenesense.photography`, with no Spring and no AI in its core ([PHASE-5-PLAN](docs/PHASE-5-PLAN.md)). From scene facts, equipment and an intent, it recommends:
  - shooting mode, aperture, shutter speed, ISO;
  - focus mode, focus area, metering, white balance, exposure compensation;
  - equipment advice and alternatives.
- **Every setting** carries a status and evidence sources (ADR-0005), and an explanation: reason, expected result, trade-offs and adjustment.
- **No guessed shutter speed:** without a meter reading, shutter speed is `REQUIRES_METERING`, with the slowest safe speed (the *shutter floor*) given separately.
- **Camera-meter loop:** from the user's meter reading, exact settings that keep the metered exposure.
  - ISO rises up to the intent's ceiling.
  - A tripod at base ISO is recommended when camera shake alone sets the floor.
  - Some subjects limit the shutter speed even on a tripod, so ISO rises instead: a still person or animal (1/60 s), and stars (500 ÷ focal length × crop factor, so they don't trail).
  - ISO goes higher, with a warning, when subject motion needs it.
  - When the equipment can't reach the exposure, the result is `UNSUPPORTED_BY_EQUIPMENT` (ND filter or Bulb mode advice).
- **Exposure maths** in exact third stops, labelled with the nominal values cameras show.
- **Intents as versioned data:** `photography/intents/*.json`.
  - `BALANCED` is the default; its weights follow the Balanced spec.
  - `MAXIMUM_SHARPNESS`: lens sweet spot capped by diffraction, base ISO, twice the hand-holding margin, tripod advice.
  - The other seven canonical intents are refused until configured.
- **Heuristics as versioned data:** `photography/heuristics.v1.json`, each value with its reason. Motion shutter speeds, stabilisation credit, diffraction, sweet spot, aperture targets per scene.
- **Startup validation:** an invalid data file stops the application.
- **Decision:** the canonical intent list is the nine intents in PROJECT-INSTRUCTIONS §4 (roadmap decision 1).
- **Tests:** 5 new test classes (107 tests) against clearly labelled mock equipment:
  - exposure maths and the third-stop tables;
  - data loading and validation;
  - the TDD §6.3 example;
  - Balanced adapting to landscape, portrait and bird in flight;
  - Maximum sharpness against Balanced;
  - uncertain movement;
  - variable-aperture zooms and stabilisation;
  - the meter loop;
  - a still person and the night sky;
  - an invariant sweep of 1,656 combinations: values within equipment limits; metered exposure kept exactly; any shutter speed below the floor, or below the subject's own limit, always warned about.

### Added: Phase 3 (AI scene analysis, backend)

- **`POST /api/v1/scene-analyses`** (multipart: `image`, optional `additionalContext`) and **`GET /api/v1/scene-analyses/{id}`**. Only the owner can read an analysis.
- **OpenAI Responses API** with strict Structured Outputs (`scene-facts.v1` schema, `scene-analysis.v1` prompt), `store: false`. The model returns scene facts only: categorical confidence, and observations kept apart from assumptions and uncertainties. No camera settings (ADR-0005).
- **HTTP client:** Spring RestClient with timeouts, and retries with back-off for 429, 5xx and connection failures ([ADR-0007](docs/adr/0007-openai-http-client.md)).
- **Output validation:** unknown fields and enum values, missing fields, blank or runaway text, and oversized lists are refused. Refusals and incomplete answers are reported separately.
- **Upload validation:** JPEG sniffed from the bytes; at most 2 MB and 2048 px; at least 256 px; corrupt or truncated files refused.
- **Rate limit:** 30 analyses per user per hour.
- **New error codes:** `ANALYSIS_REFUSED` (422), `ANALYSIS_FAILED` (502), `ANALYSIS_UNAVAILABLE` (503), `ANALYSIS_TIMEOUT` (504).
- **Usage and cost tracking:** an `ai_usage` record for every AI request, with outcome, tokens, latency, attempts and estimated cost (from configured prices only).
- **Images are never stored;** analyses keep only dimensions and size. Without `OPENAI_API_KEY` the app runs and analysis answers 503. `prod` refuses to start without a key and model.
- **Tests:** 10 new test classes (66 tests):
  - the scene-facts schema against its Java record;
  - image validation;
  - the OpenAI client against a real local HTTP server (retries, `Retry-After`, quota, timeouts, connection failures);
  - the provider (request shape, refusals, invalid output);
  - the service;
  - the properties;
  - end-to-end API tests, including ownership, rate limiting, unconfigured analysis, and Tomcat's upload limit.
- **Docs:** API specification, database schema, AI prompts, architecture, roadmap.

### Added: Phase 3 (AI scene analysis, web app)

- **Analyze:** the captured-frame screen gains an optional scene description (500 characters, counted as the server counts them) and an Analyze scene button. Nothing is uploaded until it's tapped, and the screen says where the frame goes and that it isn't stored.
- **Progress:** an "Analysing the scene…" status with Cancel. Cancel, Retake, Discard and leaving the screen all abort the upload.
- **Results:** scene, primary subject, lighting, movement, challenges and composition, laid out as readouts.
  - Each rated fact shows its confidence; low confidence reads "Uncertain".
  - What the AI saw, assumed and couldn't tell are listed separately.
  - Brightness is labelled as an estimate from the phone's frame, not a measurement.
  - An unusable frame gets a warning first.
  - Camera settings show as not available until Phase 5.
- **Errors:** each `ANALYSIS_*` code and the rate limit get their own message and actions. Refused frames offer only Retake; others offer Try again with the same frame and description, and say how long to wait when the server does.
- **API client:** multipart uploads; abort detection that works across realms (a cancelled request was reported as "no connection" outside the browser).
- **Local proxy:** the `/api` rewrite timeout raised from Next.js's 30 s default to 200 s, so slow analyses reach the browser as API responses.
- **Tests:** 38 new Vitest tests (schema drift against the backend's JSON Schema, error mapping, multipart upload, results view, the full analyse flow including aborts) and 2 Playwright tests (real canvas JPEG uploaded as multipart; error and retry).
- **Verified** against the real OpenAI API through the Next.js proxy.

### Fixed

- **A padded list item could fail a whole analysis.** In 1 of 3 real calls, the model returned an observation over the 400-character limit, and the analysis failed with `ANALYSIS_FAILED`. The successful answers ended their last observation with stray whitespace, so padding is the likely cause. The provider now trims every text value and collapses whitespace runs before validating; content is never shortened, and text still too long fails as before, now with its raw and normalised lengths in the log (never the text). After the fix, 5 of 5 real calls succeeded. Those calls can't show whether trimming was needed, so the cause remains likely rather than proven.

### Added: Phase 2 (camera integration)

- **Scene Analyzer** (`/analyze`):
  - The camera starts only when you tap Start camera.
  - Full-screen live preview at the stream's true aspect ratio, with a "Camera on" indicator.
  - Rule-of-thirds composition grid.
  - Camera switching and flashlight, shown only where the device supports them.
- **Capture:** one still frame, scaled to at most 1536 px on the long edge and encoded as JPEG of at most 1.5 MB, with no EXIF metadata. Held in memory only, with Retake and Discard. Analysis follows in Phase 3, and the screen says so.
- **Camera privacy:** the camera stops on close, after capture, when leaving the screen, and when the page is hidden (shown as "Camera paused").
- **Error states:** blocked permission (including a warning before you start if it is already blocked), no camera, camera busy, camera interrupted, insecure context, unsupported browser.
- **Home:** link to the Scene Analyzer.
- **Tests:** 58 new Vitest tests for the camera, and Playwright browser tests (Chromium fake camera) added to CI.
- **Docs:** [PHASE-2-PLAN](docs/PHASE-2-PLAN.md), [ADR-0006](docs/adr/0006-client-side-frame-capture.md), and a device test checklist.

### Fixed

- Frontend CI type-check failed on a clean checkout. `typecheck` now runs `next typegen` first.

### Added: Phase 1 (foundation)

#### Backend

- Spring Boot 4.1.3 API on Java 21.
- Typed, validated configuration. A `prod` safety check refuses development-only settings.
- MongoDB with explicit index creation and auditing from an injectable clock.
- Authentication:
  - register, login, refresh and logout;
  - `GET /users/me`;
  - Argon2id password hashing;
  - ES256 access tokens (15 min);
  - rotating refresh tokens stored as SHA-256, with family revocation on reuse, in an httpOnly SameSite=Strict cookie.
- Roles `USER`, `ADMIN`, `CONTENT_MANAGER`.
- One error format for every error path: RFC 9457 problem details with `code`, `timestamp`, `details` and `traceId`, backed by an error-code catalogue.
- Correlation ids (`X-Request-Id`), request-body limit (64 KB), security headers, and auth rate limiting (Bucket4j, per instance).
- Health probes: liveness, readiness (MongoDB), build info.

#### Frontend

- Next.js 16.5 with TypeScript strict, Tailwind 4 and shadcn/ui.
- Dark photography-oriented theme.
- Navigation: bottom tabs on phones, side rail on desktop.
- Sign-in and registration forms, with server field errors mapped onto fields.
- Session restore from the refresh cookie, route guard with `returnTo`, and single-flight token refresh serialised across tabs.
- Honest "Phase N" placeholders for screens not yet built.
- Web app manifest.

#### Tooling

- Docker Compose with MongoDB Atlas local.
- Dockerfiles for the API and web app (not yet built or verified).
- GitHub Actions CI.
- Makefile and a JWT key-generation script.

#### Tests

- Backend: 25 unit and 30 integration tests.
- Frontend: 34 tests.

#### Docs

- ARCHITECTURE, API-SPECIFICATION, DATABASE-SCHEMA, TESTING-STRATEGY and IMPLEMENTATION-ROADMAP.
- Provisional UI-DESIGN-GUIDE.
- ADRs 0001–0005.

### Changed from the Phase 1 plan

- `POST /auth/register` returns **202 Accepted** instead of 201. The response is identical whether or not an account was created, so 201 would claim something that may not have happened.
- Theme tokens live in `src/app/globals.css` rather than `src/styles/tokens.css`, because the shadcn/ui CLI manages that file.
- Integration tests can use `SCENESENSE_TEST_MONGODB_URI` instead of Testcontainers when Docker is unavailable.
- Refresh is serialised across browser tabs with the Web Locks API. Without it, two tabs refreshing at once would trigger reuse detection and sign the user out.
