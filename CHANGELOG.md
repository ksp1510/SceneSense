# Changelog

All notable changes to SceneSense. Format: [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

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
