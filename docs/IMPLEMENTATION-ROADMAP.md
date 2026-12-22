# SceneSense Implementation Roadmap

Phases follow [TDD §18](TDD.md#18-implementation-roadmap). Each phase ends with working, tested functionality before the next begins (PROJECT-INSTRUCTIONS §11).

| Phase | Scope | Status | Depends on |
|---|---|---|---|
| 1 Foundation | Monorepo, config, MongoDB, auth, errors, health, frontend shell, CI | **Done** (2026-12-10). See [CHANGELOG](../CHANGELOG.md) | — |
| 1b Deployment | **Free first deployment** ([ADR-0008](adr/0008-free-tier-hosting.md), [DEPLOYMENT](DEPLOYMENT.md)): Vercel (web), Render (API, `render.yaml`), Atlas M0; only Vercel can reach `/api`; OpenAI timeouts within Vercel's 120 s. **Later, AWS:** ECS + ALB, CloudFront, Secrets Manager; CloudFront and ALB timeouts above the analysis worst case (about 3 × `OPENAI_TIMEOUT`) | Free setup: **live** (2026-12-17): web app on Vercel, API on Render (Singapore), Atlas M0; sign-up and sign-in verified through Vercel. Still to check: the visitor IP the API sees (DEPLOYMENT §5). AWS: not started | 1 |
| 2 Camera integration | `useCamera` hook, preview, permissions, still capture, resize/compress, composition grid, torch; Android and iOS browser testing; Playwright | **Done** (2026-12-10), except real-device testing (owner checklist in [PHASE-2-PLAN §4](PHASE-2-PLAN.md#4-device-test-checklist-owner)) | 1 |
| 3 AI scene analysis | Provider interface; OpenAI Responses API with structured outputs; scene-facts schema; confidence and uncertainty; usage and cost tracking; image upload validation; optional manual scene description | **Done** (2026-12-17): `POST`/`GET /scene-analyses`, OpenAI client, validation, usage tracking; Analyze → results in the web app. Verified against the real OpenAI API. | 1, 2 |
| 4 Camera equipment | Camera and lens catalogue from verified sources; generic profiles; user equipment CRUD; capability validation | **In progress.** Plan approved 2026-12-18 ([PHASE-4-PLAN](PHASE-4-PLAN.md)). Step 1 (catalogue foundation: data model, validation, compatibility, engine mapping, read API) implemented 2026-12-18, with no entries yet. Step 2 drafted: 21 cameras, 18 lenses and 9 mounts across all seven manufacturers, from manufacturer pages read in the browser, all `UNVERIFIED` and awaiting the owner's verification ([PHASE-4-PLAN §13](PHASE-4-PLAN.md#13-step-2-progress)). Step 3a (saved equipment backend: `/equipment`, recommendations by saved kit or catalogue id) built ([§14.5](PHASE-4-PLAN.md#145-step-3a-as-built)). Step 3b (the screens: add and edit kits, My equipment, the results picker, moving browser gear) built ([§14.6](PHASE-4-PLAN.md#146-step-3b-as-built)). Step 4 (manufacturer names for shooting mode, focus mode and metering) built, with names drafted for all seven manufacturers and awaiting verification ([§16](PHASE-4-PLAN.md#16-step-4-as-built)). Next: the owner verifies the entries and names; Phase 4 is then done | 1 |
| 5 Photography intelligence | Canonical intent enum and versioned intent data; exposure (EV₁₀₀) maths; meter-reading loop (ADR-0005); ranking; compatibility validator | **Done** (2026-12-18). Step 1: the engine, with `BALANCED` and `MAXIMUM_SHARPNESS`. Step 2: `POST /recommendations`, settings on the results screen, meter-reading loop, generic profiles and user-entered gear. Step 3: the other seven intents ([CREATIVE-INTENTS](CREATIVE-INTENTS.md)). Every intent's values are provisional until the owner's review (and the Phase 8 expert review). See [PHASE-5-PLAN](PHASE-5-PLAN.md) | 3, 4 |
| 6 Knowledge base | Ingestion, chunking, embeddings, Atlas Vector Search, hybrid retrieval, source attribution | **Done** (2026-12-22). [PHASE-6-PLAN](PHASE-6-PLAN.md) approved 2026-12-18 (K1–K10). Merged: 6a knowledge backend; 6b 15 guides; 6c Learning Centre, Learn more, related reading; 6d Atlas Vector Search, optional (DEPLOYMENT §6a), memory is the default; 6e Ask SceneSense. Checked with real OpenAI calls (semantic recall@3 0.98) and against Atlas. Still with the owner: reviewing the draft guides; the Handbook file (permission confirmed); verified page references for manual links | 1 (data: content licensing) |
| 7 History and feedback | Saved analyses, notes, favourites, feedback, deletion, image-retention consent | **Done** (2026-12-18). Plan approved 2026-12-18 ([PHASE-7-PLAN](PHASE-7-PLAN.md)): 7a history backend ([§10](PHASE-7-PLAN.md#10-step-7a-as-built)), 7b screens ([§11](PHASE-7-PLAN.md#11-step-7b-as-built)), 7c compare ([§12](PHASE-7-PLAN.md#12-step-7c-as-built)) |
| 8 Testing and release | AI evaluation set, device matrix, expert review, production release | **Planned.** [PHASE-8-PLAN](PHASE-8-PLAN.md) approved 2026-12-22 (R1–R10 as proposed: private beta v0.9.0 on the free hosting). Next: step 8a (release hardening) | All |

## Can run in parallel

- Phase 2 and Phase 4 are independent of each other.
- Phase 6 ingestion can start alongside Phase 3, once content licensing is settled.
- Phase 5's exposure maths, intent model and compatibility validator are pure domain code. They can be built and unit-tested against fixtures before Phases 3 and 4 finish.

## Decisions still needed

| # | Decision | Needed by |
|---|---|---|
| 1 | ~~Canonical intent list~~ **Decided** (2026-12-17): the nine intents in PROJECT-INSTRUCTIONS §4, using `MAXIMUM_SHARPNESS`. The TDD's `MAXIMUM_DETAIL` and the PRD's "Cinematic" are not used. | Phase 5 |
| 9 | ~~How equipment reaches the engine before Phase 4's verified catalogue~~ **Decided** (2026-12-17): both, generic profiles and user-entered gear ([PHASE-5-PLAN §6](PHASE-5-PLAN.md#6-step-2-api-and-screens)) | Phase 5 step 2 |
| 2 | ~~Source for verified camera and lens specifications, and its licence~~ **Decided** (2026-12-18): manufacturer spec pages and manuals, drafted from fetched pages and verified by the owner; the catalogue in versioned repo files ([PHASE-4-PLAN §2](PHASE-4-PLAN.md#2-decisions)) | Phase 4 |
| 3 | ~~Rights to ingest the *Digital Photography & Camera Master Handbook*~~ **Decided** (2026-12-18): the owner confirms written permission; the owner keeps it on file ([PHASE-6-PLAN §10](PHASE-6-PLAN.md#10-owner-decisions-2026-12-18)). The file is still to be supplied. | Phase 6 |
| 4 | ~~OpenAI client: official Java SDK, Spring AI, or WebClient~~ **Decided:** Spring RestClient ([ADR-0007](adr/0007-openai-http-client.md)) | Phase 3 |
| 5 | ~~Absolute refresh-session lifetime~~ **Decided** (2026-12-22): 90 days (PHASE-8-PLAN R8), built in step 8a | Before production |
| 6 | Email verification and password reset need AWS SES and appear in no phase | Before public launch |
| 7 | Shared rate-limit store (Redis) when running more than one API instance | Phase 1b |
| 8 | Content Security Policy for the web app (needs nonces with Next.js) | Phase 1b |
