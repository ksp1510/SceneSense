# SceneSense Testing Strategy

The full strategy for AI evaluation, device testing and expert review is in [TDD §16](TDD.md#16-testing-strategy). This document covers what exists and how to run it.

## How to run

| Suite | Command | Needs |
|---|---|---|
| Backend unit (`*Test`) | `cd backend && ./mvnw test` | Nothing |
| Backend integration (`*IT`) | `cd backend && ./mvnw verify` | Docker (Testcontainers `mongo:8.0`), **or** `SCENESENSE_TEST_MONGODB_URI` pointing at a disposable MongoDB |
| Frontend | `cd frontend && npm test` | Nothing (MSW mocks the API) |
| Static checks | `make lint` | Spotless, ESLint, `tsc --noEmit`, Prettier |
| Everything | `make test` | As above |

CI (`.github/workflows/ci.yml`) runs all suites and the frontend production build on every push to `main` and every pull request.

**Rule:** a suite that could not run in an environment is reported as *not run*, never as passing.

`SCENESENSE_TEST_MONGODB_URI` exists for machines without Docker. The integration tests clear the `users` and `refresh_tokens` collections of the `scenesense_test` database, so never point it at a database whose data matters.

## Backend

### Unit tests

| Class | Covers |
|---|---|
| `PasswordPolicyTest` | Length counted in code points; guessable values; repeated characters |
| `EmailAddressesTest` | Trimming, NFC, locale-independent lower-casing |
| `JwtTokensTest` | Claims and header; expiry distinguished from other failures (fixed clock); clock skew; wrong key; PEM loading; wrong curve; malformed PEM; missing keys stop startup |
| `InMemoryRateLimiterTest` | Capacity, `Retry-After`, independent keys, disabled mode |
| `ProductionSafetyCheckTest` | `prod` refuses development settings |

### Integration tests (full application + MongoDB, MockMvc)

| Class | Covers |
|---|---|
| `AuthFlowIT` | Register → login → me → refresh → logout; cookie attributes; replayed refresh token revokes the family; tokens stored as hashes; duplicate registration indistinguishable and harmless; Argon2id; one error for wrong password and unknown email; disabled accounts; input validation |
| `RateLimitIT` | Login per-email limit returns 429 with `Retry-After` |
| `RegistrationDisabledIT` | `SCENESENSE_REGISTRATION_ENABLED=false` |
| `ErrorResponsesIT` | Problem-detail shape for 401 (missing, expired, wrong issuer, garbage), 403, 404, 400 validation, 400 malformed JSON, 413, 500 (no internals); `X-Request-Id` echo; security headers |
| `HealthIT` | Liveness and readiness UP; details hidden; build info; non-public actuator endpoints need authentication; required indexes exist |
| `ReadinessWithoutDatabaseIT` | MongoDB unreachable → readiness 503, liveness 200 |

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

## Not yet covered

- **Cross-tab refresh:** serialised with the Web Locks API, but not tested automatically, because jsdom has no `navigator.locks`.
- **Browser end-to-end tests** (Playwright): planned for Phase 2, when camera flows need real browsers.
- **Container image builds:** run in CI once a Docker build job is added (Phase 1b).
