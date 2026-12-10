# SceneSense — Phase 1 Implementation Plan (Foundation)

**Status:** Approved with the recommended decisions D1–D9 and implemented on 2026-12-10. Deviations are listed in [CHANGELOG.md](../CHANGELOG.md#changed-from-the-phase-1-plan).
**Date:** 2026-12-09
**Inputs:** [PRD](PRD.md), [TDD](TDD.md), [Balanced intent spec](CREATIVE-INTENT-BALANCED.md), [Project instructions](PROJECT-INSTRUCTIONS.md)

## 1. Starting point

- The repository was empty when this plan was written, so Phase 1 is greenfield.
- The PRD and TDD are complete and agree on Phase 1 scope.
- The project's "Design Guide" specifies the Balanced creative intent, not a UI design system. No colour, typography, spacing or component rules exist yet, so Phase 1 creates a provisional `UI-DESIGN-GUIDE.md` with dark-theme tokens.

## 2. Decisions requiring approval

| # | Decision | Recommendation | Reason |
|---|---|---|---|
| D1 | Spring Boot version | **Spring Boot 4.1.x** instead of 3.x | Spring Boot 3.5 (the last 3.x line) lost open-source support on 2026-06-30, and 4.0's OSS support ends 2026-12. 4.1 is supported until 2027-07. The TDD already says to use the currently supported release. Java 21 is supported. |
| D2 | Next.js version | Latest 16.x patch, pinned via lockfile | Several critical security fixes shipped in 16.x patch releases during 2026; older minors were not patched. |
| D3 | Browser token storage | Access JWT in memory; refresh token in an httpOnly, Secure, SameSite=Strict cookie, rotated on use and stored hashed | Keeps tokens away from XSS-readable storage and supports revocation. |
| D4 | Origin topology | Frontend and API on one origin: Next.js rewrites in dev, CloudFront path routing (`/api/*` → ALB) in AWS | Avoids cross-site cookie and CORS complexity. |
| D5 | JWT implementation | Spring Security OAuth2 Resource Server (Nimbus), ES256 | Built in; no third-party JWT library. Prod keys from Secrets Manager; dev uses an ephemeral key with a warning. |
| D6 | Error format | RFC 9457 `ProblemDetail` extended with the TDD's `code`, `timestamp`, `details`, plus `traceId` | Keeps the TDD contract, uses Spring's native standard. |
| D7 | Local MongoDB | Docker Compose with `mongodb/mongodb-atlas-local`; Atlas for staging/prod | Supports Atlas Vector Search locally, so Phase 6 (RAG) needs no database switch. |
| D8 | Registration | Open, behind `SCENESENSE_REGISTRATION_ENABLED` | Easy to close for a private beta. |
| D9 | AWS deployment | Deferred to Phase 1b; Phase 1 ships Dockerfiles and CI only | Requires the owner's AWS account. |

## 3. Scope

**In scope**
- Monorepo (backend + frontend), Docker Compose, CI.
- Environment-based configuration that fails fast when invalid.
- MongoDB connection, auditing, explicit index creation, connection health.
- Authentication: register, login, refresh, logout, `GET /users/me`; roles `USER`, `ADMIN`, `CONTENT_MANAGER`.
- Global API error handling and error-code catalogue.
- Health: Actuator liveness, readiness (with MongoDB), build info.
- Security baseline: password hashing, auth rate limiting, security headers, request-size limits, correlation IDs.
- Frontend shell: dark theme, five-tab navigation (Home / Analyze / Learn / History / Profile), login/register, typed API client, route protection.
- Tests and documentation.

**Out of scope:** camera, OpenAI, equipment, recommendation engine, RAG, history, email verification and password reset (need SES), AWS provisioning. Placeholder tabs state "Available in Phase N" and do not pretend to work.

## 4. Repository structure

```text
scenesense/
├── backend/                      # Spring Boot 4.1, Java 21
│   └── src/main/java/com/scenesense/
│       ├── config/               # validated @ConfigurationProperties, Mongo, Jackson, clock
│       ├── common/error/         # ErrorCode, ApiException, GlobalExceptionHandler
│       ├── common/web/           # CorrelationIdFilter
│       ├── security/             # SecurityConfig, JWT, key provider, rate limiter, entry points
│       ├── auth/                 # AuthController, AuthService, RefreshTokenService, DTOs
│       ├── users/                # User document, repository, service, /users/me
│       └── health/               # health indicators, build info
│       # later phases: equipment/, scene/, ai/, photography/, knowledge/, history/, feedback/
├── frontend/                     # Next.js 16, TypeScript strict, Tailwind, shadcn/ui
│   └── src/
│       ├── app/(auth)/login, register
│       ├── app/(app)/home, analyze, learn, history, profile
│       ├── components/{ui,layout,common}
│       ├── features/auth/{api,hooks,schemas,components}
│       ├── lib/api/              # fetch client, ApiError, problem-detail parser, refresh
│       ├── lib/env.ts            # Zod-validated public env
│       ├── providers/
│       └── styles/tokens.css
├── docs/                         # required docs + adr/
├── infra/docker-compose.yml
├── .github/workflows/ci.yml
├── .env.example
└── Makefile
```

The TDD's `dashboard/equipment/settings` routes map onto the five-tab navigation; Equipment and Preferences live under Profile. Business logic lives in `features/*`, not in pages.

## 5. Backend design

- **Configuration:** typed, `@Validated` properties per concern. Profiles `local`, `test`, `prod`. Prod forbids ephemeral keys and hides Actuator details.
- **MongoDB collections:**
  - `users`: `email` (unique, normalised), `passwordHash`, `displayName`, `roles`, `preferences{experienceLevel, preferredUnits}`, `status`, audit timestamps, `@Version`.
  - `refresh_tokens`: `tokenHash` (SHA-256, unique), `userId`, `familyId`, `expiresAt` (TTL index), `revokedAt`, `replacedBy`, `createdAt`, truncated user agent.
  - Indexes created by an explicit `IndexInitializer`, not auto-index-creation.
- **Auth flow:** register returns 201 without revealing whether an email exists; login returns an access token (15 min) and sets the refresh cookie (14 days, `Path=/api/v1/auth`); refresh rotates tokens and revokes the whole family on reuse; logout revokes the family and clears the cookie. Argon2id via `DelegatingPasswordEncoder`; password length 12–128.
- **Errors:** one `@RestControllerAdvice`; 401/403 use the same writer. Codes: `VALIDATION_FAILED`, `MALFORMED_REQUEST`, `AUTHENTICATION_REQUIRED`, `INVALID_CREDENTIALS`, `TOKEN_EXPIRED`, `TOKEN_INVALID`, `ACCESS_DENIED`, `RESOURCE_NOT_FOUND`, `CONFLICT`, `RATE_LIMITED`, `PAYLOAD_TOO_LARGE`, `REGISTRATION_DISABLED`, `SERVICE_UNAVAILABLE`, `INTERNAL_ERROR`. No stack traces to clients.
- **Health:** public liveness, readiness (MongoDB ping) and info; everything else admin-only or on a non-public management port.
- **Cross-cutting:** `X-Request-Id` correlation in MDC and error bodies; Bucket4j rate limiting behind an interface (Redis-replaceable); HSTS (prod), `nosniff`, frame denial, strict referrer policy; body size caps; injectable clock.

## 6. Frontend design

- Typed `fetch` client: attaches the in-memory token, parses `ProblemDetail` into `ApiError`, performs one single-flight refresh on `TOKEN_EXPIRED`, then retries.
- TanStack Query holds `me`; silent refresh on load restores the session; logout clears the cache.
- `(app)` layout gates rendering and redirects to `/login?returnTo=…`. The API enforces security.
- React Hook Form + Zod; server `VALIDATION_FAILED` errors map onto fields.
- `NEXT_PUBLIC_*` validated with Zod; no secrets in the frontend.
- Dark, photography-oriented theme via CSS variables; bottom tabs on mobile, side rail on desktop; loading, error, empty and backend-unreachable states.

## 7. Environment variables

| Variable | Where | Use |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | backend | `local` / `test` / `prod` |
| `MONGODB_URI` | backend (secret) | Connection string |
| `MONGODB_DATABASE` | backend | `scenesense` |
| `JWT_PRIVATE_KEY` / `JWT_PUBLIC_KEY` | backend (secret) | ES256 PEM keys (required in prod) |
| `JWT_ISSUER`, `JWT_ACCESS_TTL`, `JWT_REFRESH_TTL` | backend | Token settings |
| `CORS_ALLOWED_ORIGINS` | backend | Empty by default (same origin) |
| `SCENESENSE_REGISTRATION_ENABLED` | backend | D8 |
| `AUTH_RATE_LIMIT_*` | backend | Bucket sizes |
| `API_PROXY_TARGET` | frontend (server only) | Rewrite target for `/api/*` |
| `NEXT_PUBLIC_APP_NAME`, `NEXT_PUBLIC_APP_ENV` | frontend | Display only |
| `OPENAI_API_KEY`, `OPENAI_MODEL`, … | — | Documented; not read until Phase 3 |

Only external dependency in Phase 1: MongoDB.

## 8. Work breakdown

```text
A  Repo, tooling, Compose, CI ─┬─► B  Backend skeleton + config + Mongo ─► C  Errors ─► D  Auth ─► E  Health
                               └─► F  Frontend skeleton + tokens + shell ─► G  API client + auth screens (needs C/D contracts)
H  Docs + ADRs (alongside, finalised last)
```

B→E and F run in parallel. G joins on the error/auth contract, written first into `API-SPECIFICATION.md` and mocked with MSW.

## 9. Testing

- **Backend unit:** password policy, token hashing/rotation/reuse detection, JWT claims and expiry (fixed clock), error mapping, rate limiter.
- **Backend web slices:** `ProblemDetail` shape for validation, 401/403, malformed JSON, oversized bodies.
- **Backend integration (Testcontainers + MongoDB):** register → login → me → refresh → reuse detected → logout; unique-email and TTL indexes; readiness DOWN when MongoDB is unreachable.
- **Frontend (Vitest, Testing Library, MSW):** problem-detail parsing, single-flight refresh, form validation incl. server field errors, route guard, navigation shell at mobile and desktop widths.
- **Tooling:** ESLint, `tsc --noEmit`, Prettier, Spotless.
- Any suite that cannot run in a given environment is reported as not run, never as passing.

## 10. Documentation

Full: `README.md`, `ARCHITECTURE.md`, `API-SPECIFICATION.md`, `DATABASE-SCHEMA.md`, `TESTING-STRATEGY.md`, `IMPLEMENTATION-ROADMAP.md`, `CHANGELOG.md`. Provisional: `UI-DESIGN-GUIDE.md`. Stubs: `AI-PROMPTS.md` (Phase 3), `KNOWLEDGE-BASE-DESIGN.md` (Phase 6).

ADRs: 0001 Spring Boot 4.1 · 0002 Token strategy · 0003 ProblemDetail errors · 0004 Atlas-local for dev · 0005 Exposure is never inferred from phone imagery.

## 11. ADR-0005 summary: phone imagery and exposure

- The phone frame is evidence about scene **content** (subject, movement, contrast pattern, light direction, colour cast), never about **exposure**. Auto-exposure, HDR merging and tone mapping have already altered it, and `getUserMedia` + canvas frames carry no EXIF.
- Every recommended value carries a status (`FIXED`, `RANGE`, `REQUIRES_METERING`, `UNSUPPORTED_BY_EQUIPMENT`) and an evidence source (`SCENE_INFERENCE`, `EQUIPMENT_SPEC`, `USER_METER_READING`, `USER_INPUT`). The UI never shows `REQUIRES_METERING` as a number.
- Camera-meter adjustment loop (Phase 5): the engine chooses intent-driven settings (aperture for depth of field, minimum shutter for motion and focal length, ISO ceiling); the user enters their real camera's metered reading; the engine computes exact equivalents with EV₁₀₀ and validates them against equipment limits.

## 12. Gaps logged for later phases

1. Intent names differ: TDD `MAXIMUM_DETAIL`, instructions `MAXIMUM_SHARPNESS`, PRD mentions "Cinematic". One canonical enum in Phase 5.
2. `camera_models.shutterRange` example is ambiguous. Model shutter speeds as rationals with explicit slowest/fastest and mechanical/electronic/bulb flags (Phase 4).
3. Generic camera profiles have no schema yet (Phase 4).
4. OpenAI client: TDD says Spring AI or official Java SDK; instructions say WebClient. ADR in Phase 3.
5. Image-retention consent has no data field or UI flow (Phase 7).
6. Email verification and password reset need SES and are in no phase.
7. PWA manifest/service worker unassigned; add manifest in Phase 1, offline caching later.

## 13. Phase 1 acceptance criteria

- `make up && make dev` starts MongoDB, API and web app from `.env.example` values.
- Register, log in, survive reload (silent refresh), log out. A replayed refresh token is rejected and revokes its family.
- All errors (401, 403, 404, validation, 500) return the documented `ProblemDetail` shape with `traceId`.
- Readiness DOWN when MongoDB is unavailable; liveness stays UP.
- Invalid configuration stops startup with a clear message; prod refuses ephemeral keys.
- All test suites pass in CI; anything not run is reported as such.
- Docs and ADRs committed and consistent with the code.
