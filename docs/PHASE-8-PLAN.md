# Phase 8 plan: Testing and release

**Status:** proposed on 2026-12-22. Waiting for the owner's decisions R1–R10 (§2). Nothing is built yet.

## 1. Goal and scope

Phase 8 takes SceneSense from "every feature works in tests" to a first release that real people can use and trust. TDD §18 lists five pieces of work: run the automated tests, validate the AI's output, test on real devices, get a photography expert's review, and deploy a production release. The PRD's acceptance criteria (§11) say when the release is ready, and §6 maps each one to evidence.

### What exists

- Automated tests: 356 backend unit and 111 integration tests, 259 frontend unit tests, 15 Playwright tests, all run in CI on every PR.
- A free deployment: Vercel, Render (free, sleeps when idle) and Atlas M0. It went live on 2026-12-17, deploys from `main` when CI passes, and has been checked for sign-up and sign-in only.
- Real-API checks done in earlier phases: scene analysis (Phase 3), Ask SceneSense and semantic search (6e), Atlas search (6d).

### What's missing for a release

| Area | Gap |
|---|---|
| AI evaluation | No set of real photos with expected answers. Scene analysis has been checked on a handful of frames only. TDD §16 asks for a curated set covering bright landscapes, backlit portraits, indoor low light, motion, wildlife, night, macro, high contrast and mixed light. |
| Settings evaluation | The engine is unit-tested against the maths, but no photographer has reviewed its settings for real scenes. |
| Devices | No real-phone testing yet (PHASE-2-PLAN §4 checklist). Playwright runs Chromium only, because WebKit and Firefox have no usable fake camera. |
| Expert content | 21 cameras, 18 lenses and the manufacturer names await the owner's verification (Phase 4), and the 15 guides are drafts (Phase 6). In production, unverified catalogue entries are hidden, so the catalogue would be empty. |
| Privacy | No privacy notice, and no way to delete an account; users can delete history and equipment only. Atlas backups are off, and nothing says how long deleted data survives in backups. |
| Security | No Content Security Policy (decision 8). Refresh sessions have no absolute lifetime (decision 5). Atlas Network Access was still open to `0.0.0.0/0`. The deployment's client-IP check (DEPLOYMENT §5.3) isn't done. |
| Accessibility | Labels and roles are tested, but there's no automated accessibility audit and no screen-reader pass. |
| Operations | No measured analysis latency or success rate, no uptime check, no release version or rollback steps. |
| Accounts | Email verification and password reset need an email service (decision 6). |

### Not in Phase 8

- Moving to AWS (Phase 1b "later"), unless the owner chooses it under R2.
- New features, new creative intents or new manufacturers.
- A native app.

## 2. Decisions for the owner

| # | Decision | Proposal | Why |
|---|---|---|---|
| R1 | Who the first release is for | **A private beta:** the owner plus invited testers. Registration stays closed (`SCENESENSE_REGISTRATION_ENABLED=false`); the owner creates testers' accounts or opens registration for a short window. | A public launch needs email verification and password reset (decision 6), an email service and a support route. A private beta gets real feedback without them, and keeps OpenAI spending bounded. |
| R2 | Hosting for the release | **Stay on the free plans for the private beta,** and record that two PRD targets aren't met there. Render's free instance sleeps, so the first request after a quiet spell waits for a cold start (5–10 s is the target), and 99.5% availability isn't promised on free plans. Before a public launch, move the API to an always-on paid instance or to AWS; the owner checks current prices. | No cost for the beta. The targets are about the public product. |
| R3 | The AI evaluation photos | **About 30 photos the owner takes,** across TDD §16's categories (about three each), taken with a phone as the app would see them. **No identifiable people** unless they have agreed. The owner labels each with the expected scene type, main subject, light and movement. Photos are kept **outside git** (a git-ignored folder); only the labels and results go in the repo. | Real frames from the target device are the only honest test of scene analysis. Photos of people need consent. Keeping images out of git keeps the repository small and the photos private. |
| R4 | Who reviews as the photography expert | **The owner names a reviewer.** If there's none, the owner reviews and the docs say "reviewed by the owner" rather than "expert reviewed". The reviewer covers the evaluation settings (step 8b), the guides (checklist exists) and, optionally, the catalogue. | "Expert reviewed" must be true when it is claimed. |
| R5 | The catalogue at release | **The owner verifies the Phase 4 entries before release.** Entries left unverified stay hidden in production, as now; generic profiles and user-entered gear keep working without them. | Never present unverified specifications as verified. An empty catalogue still leaves a usable app. |
| R6 | Draft guides at release | **Show them, labelled "Not yet reviewed"** (as now), unless the review is finished first. | Hiding drafts would empty the Learning Centre and Ask SceneSense. The label is honest. |
| R7 | Accessibility target | **WCAG 2.2 AA for the core flow:** sign-in, Analyze, results, History and Learn. Checked automatically with axe in Playwright (one new dev dependency, `@axe-core/playwright`), plus one manual pass with VoiceOver or TalkBack on the owner's phone. | The PRD asks for accessible controls, contrast and screen-reader labels. Automated checks find about half of the issues; the manual pass finds the rest. |
| R8 | Absolute session lifetime (decision 5) | **90 days.** After that the user signs in again, however often they used the app. | Limits how long a stolen refresh token works. |
| R9 | Account deletion and privacy notice | **Add both:** `DELETE /users/me` removes the account and everything it owns. A `/privacy` page, drafted by Claude and approved by the owner, says what is stored, for how long, where it goes (OpenAI), and how to delete it. | A release that collects photos and history needs both. The notice must state the backup position, so the owner decides on Atlas backups first. |
| R10 | Release version | **v0.9.0 for the private beta,** tagged in git with a CHANGELOG release section. **v1.0.0 for the public launch.** | Makes the beta's status clear and gives a point to roll back to. |

## 3. Steps

| Step | Delivers | Depends on |
|---|---|---|
| 8a. Release hardening | Account deletion (`DELETE /users/me`, confirmed by password, with a screen in Profile); the privacy page; the 90-day session cap; a Content Security Policy with nonces (decision 8), tested so the camera, API and images still work; accessibility checks with axe in Playwright for the core flow, and fixes | R7, R8, R9 |
| 8b. Evaluation harness and set | A labelled set format (`evaluation/scenes.v1.json`: photo file, expected facts, equipment, expected settings ranges once reviewed); a command that runs the real scene analysis and the engine on every photo and writes a report: scene accuracy, each attribute, compatibility (must be 100%), settings inside the reviewed ranges, failures and latency. It runs by hand with the owner's key, never in CI. A CI test runs the same scoring on stored results, so the scoring itself is tested. | R3; the owner's photos and labels |
| 8c. Expert review | The reviewer fills in settings ranges for each evaluation scene and reviews the guides; findings become fixes, or are recorded as known limits | 8b; R4 |
| 8d. Devices and browsers | The owner's real-phone checklist (PHASE-2-PLAN §4, extended to the whole flow: sign in, capture, analyse, settings, save, Learn, Ask). Playwright adds Firefox and WebKit for the flows that don't need a camera (sign-in, History, Learn, equipment). Results go in a device matrix. | 8a deployed to the free hosting |
| 8e. Release | The release checklist (§5) run against the deployment; measured latency and success rates from `ai_usage`; an uptime check if the owner wants one (an external free service, set up by the owner); tag v0.9.0; release notes; rollback steps | 8a–8d |

8a and 8b can run alongside each other. 8b's harness doesn't need the photos to be built, but its first real run does. 8c needs 8b's first report.

## 4. Evaluation (step 8b in detail)

For each photo, the report records:

| Check | How | Target |
|---|---|---|
| Analysis succeeded | Status, refusal or failure | 95%+ (PRD §9) |
| Scene type | Equals the label | Reported, no fixed target until the first run; categories missed twice or more get a prompt or schema change |
| Main subject, light, movement, challenges | Each attribute against the label | Reported per attribute |
| Observation vs assumption | Spot-checked by hand on ten photos | No measured luminance or settings in the facts (prompt rule 2) |
| Settings within the equipment's limits | Engine output against the profile | **100%**; any miss is a bug |
| Settings in the reviewed range | Engine output against the reviewer's range (8c) | Reported; misses become fixes or documented limits |
| Explanation present | Every setting has reason, result, trade-offs and adjustment | 100% (PRD §9) |
| Latency | From `ai_usage` | Median and slowest reported against the 5–10 s target |
| Cost | Tokens from `ai_usage`, priced only if prices are configured | Reported |

Cost of one run: about 30 scene analyses. On 2026-12-17 one analysis used about 2,900 input and 360 output tokens; the total depends on the configured model's prices. The owner approves each paid run.

## 5. Release checklist (step 8e)

1. CI green on `main`; the tag is on that commit.
2. Every PRD §11 criterion has its evidence in §6, linked from the release notes.
3. Render: `SCENESENSE_REGISTRATION_ENABLED=false` (R1), `KNOWLEDGE_SHOW_DRAFTS` as decided (R6), `CATALOGUE_SHOW_UNVERIFIED=false`, OpenAI prices set so costs are estimated.
4. OpenAI: a monthly budget limit set in the owner's account.
5. Atlas: Network Access limited to Render's outbound addresses (DEPLOYMENT §3 step 6); backups on or off as decided and stated in the privacy notice.
6. DEPLOYMENT §5 checks, including the client-IP check (§5.3), which is still outstanding.
7. The device matrix (8d) passes on at least one recent iPhone (Safari) and one recent Android phone (Chrome).
8. Rollback: on Render, redeploy the previous commit. On Vercel, promote the previous deployment. Neither touches the database, because no release migrates data; a future one that does must say how to undo it.

## 6. Acceptance criteria and evidence (PRD §11)

| # | Criterion | Evidence today | Phase 8 adds |
|---|---|---|---|
| 1 | Rear camera on a supported mobile browser | Playwright with a fake camera | Real phones (8d) |
| 2 | Capture a scene | Playwright | Real phones (8d) |
| 3 | Classify the scene and its conditions | Phase 3 real-API check on a few frames | The evaluation set (8b) |
| 4 | Select a camera and lens | Tests; catalogue unverified | Owner verification (R5) |
| 5 | Settings within the equipment's limits | Engine unit tests | 100% on the evaluation set (8b) |
| 6 | Different photographic intentions | Tests for all nine intents | Reviewer ranges for some intents (8c) |
| 7 | Explanations for settings | Tests | Reviewer reads them (8c) |
| 8 | Relevant photography knowledge | Recall@3 0.98 with real embeddings | Guides reviewed (R6) |
| 9 | Save and revisit analyses | Tests and Playwright | Real phones (8d) |
| 10 | Supported mobile and desktop browsers | Chromium only | Firefox, WebKit, real phones (8d) |
| 11 | Camera and image privacy controls | Tests (camera stops, thumbnail consent, deletion) | Account deletion, privacy notice (8a) |
| 12 | Useful messages on AI or network failure | Tests | Seen on real phones with poor signal (8d) |

## 7. Tests

- **8a:** integration tests for account deletion (everything owned is gone, others' data untouched, tokens stop working, wrong password refused); the session cap; the CSP header present and the app working under it in Playwright; axe in Playwright on each core screen.
- **8b:** unit tests for the scoring on stored results; the harness's real run is manual.
- **8d:** Playwright projects for Firefox and WebKit on the camera-free specs.

## 8. Documents to update

TESTING-STRATEGY (evaluation, accessibility, browsers, device matrix), API-SPECIFICATION (`DELETE /users/me`), DATABASE-SCHEMA (session cap), DEPLOYMENT (release checklist, rollback, CSP), the new privacy page's source, ARCHITECTURE, CHANGELOG (release section), README (release status), the roadmap, and "As built" notes here after each step.

## 9. Risks

| Risk | Mitigation |
|---|---|
| The evaluation finds the scene analysis weak in some categories | That is its purpose. Fix the prompt or schema as a new version; or record the limit in the release notes and lower confidence for that category. |
| A CSP breaks the camera, images or Next.js scripts | Nonce-based policy, tested in Playwright before release; start in report-only mode on the deployment for a day. |
| No expert reviewer is available | R4: owner review, labelled honestly. |
| Free hosting is slow or asleep during testing | Known and recorded (R2). Testers are told the first request can take a while. |
| Photos of people in the evaluation set | R3: none without consent; images stay out of git. |
| OpenAI costs during the beta | Registration closed, per-user limits, a monthly budget limit in OpenAI, and costs estimated from configured prices. |

## 10. What the owner needs to do

- Decide R1–R10.
- Take and label the evaluation photos (R3).
- Name a reviewer, or review yourself (R4).
- Verify the catalogue entries (R5) and review the guides (R6), if they should be verified at release.
- Decide on Atlas backups and restrict Network Access.
- Test on your phones (8d).
- Set an OpenAI budget limit.
