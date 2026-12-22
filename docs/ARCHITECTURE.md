# SceneSense Architecture

**Status:** Phase 1 (foundation) implemented. Later layers are described in the [TDD](TDD.md) and added phase by phase.

## 1. System overview

```mermaid
flowchart LR
    B[Browser / PWA] -->|"/ (pages)"| W[Next.js web app]
    B -->|"/api/* same origin"| P{{"Proxy: Next.js rewrite (local)<br/>CloudFront path route (AWS)"}}
    P --> A[Spring Boot API]
    A --> M[(MongoDB)]
```

- The browser talks to **one origin**. Pages come from Next.js; `/api/*` is forwarded to the Spring Boot API. The refresh-token cookie therefore stays first-party and no CORS is needed ([ADR-0002](adr/0002-token-strategy.md)).
- The API is stateless. All state is in MongoDB, so instances can be added behind a load balancer. The one exception is the in-memory rate limiter (see §5).

The three intelligence layers required by the project (visual intelligence, photography knowledge, settings engine) start in Phases 3, 5 and 6. Phase 1 provides the platform they plug into.

## 2. Repository layout

```text
SceneSense/
├── backend/                 Spring Boot 4.1 API (Java 21)
├── frontend/                Next.js 16 web app (TypeScript, Tailwind 4, shadcn/ui)
├── infra/docker-compose.yml MongoDB (Atlas local); optional API + web containers
├── scripts/                 Developer scripts (JWT key generation)
├── docs/                    Product, design and engineering documents; adr/
├── .github/workflows/ci.yml CI: backend and frontend checks
├── .env.example             Every configuration variable
└── Makefile                 Developer commands (`make help`)
```

## 3. Backend

Package by feature under `com.scenesense`:

| Package | Responsibility |
|---|---|
| `config` | Clock, MongoDB auditing, index creation, production safety check |
| `common.error` | Error-code catalogue, `ApiException`, problem-detail building and writing, global exception handler |
| `common.web` | Correlation ids, request-body size limit, HTTP settings; `TrustedProxyFilter`: when a reverse proxy on another host forwards `/api` (Vercel → Render, [ADR-0008](adr/0008-free-tier-hosting.md)), it refuses requests without the shared secret and reads the client IP from the proxy's header. Off unless `PROXY_SHARED_SECRET` is set |
| `security` | Security filter chain, JWT keys, encoder and decoder, access-token issuing, 401/403 handlers, rate limiting |
| `auth` | Register, login, refresh, logout; refresh-token storage and rotation; password policy |
| `users` | User document, repository, `/users/me` |
| `analysis` | Scene analysis: `/scene-analyses`, upload validation, the `SceneAnalysisProvider` interface, stored analyses and AI usage records. `analysis.scene` holds `SceneFacts`, the model's output contract. |
| `ai` | OpenAI implementation of `SceneAnalysisProvider`: Responses API client with retries ([ADR-0007](adr/0007-openai-http-client.md)), Structured Outputs request, output validation. Also `OpenAiEmbeddingProvider` for the knowledge base (`/v1/embeddings`; a separate short-timeout client without retries for search queries) |

| `photography` | The settings engine (Phase 5, [PHASE-5-PLAN](PHASE-5-PLAN.md)). Pure domain code with no Spring in its core: `exposure` (EV₁₀₀ and the third-stop scales), `equipment` (camera and lens specifications the engine needs), `intent` (versioned intent profiles), `engine` (scene adapter, planner, meter-loop solver, ranking, explanations), `model` (the recommendation, each value with status and evidence per ADR-0005). `PhotographyConfig` loads and validates `resources/photography/` at startup, including the generic equipment profiles (`equipment/generic.v1.json`). |
| `recommendation` | The engine's API (Phase 5 step 2): `POST /recommendations` loads the caller's scene analysis (owner check), builds the equipment (through `equipment.EquipmentResolver`) from a generic profile, the user's values, a saved kit or a catalogue pair, runs the engine and maps the result to DTOs. Nothing stored. Also `GET /intents` and `GET /equipment/generic-profiles`. |

| `photography.catalogue` | The camera and lens catalogue (Phase 4, [PHASE-4-PLAN](PHASE-4-PLAN.md), [ADR-0009](adr/0009-catalogue-in-repo-files.md)). Pure domain code: bodies, lenses and mounts, each value group citing its manufacturer source, with verification status; whole-catalogue validation; mount and coverage compatibility, crop mode and built-in lenses (`Catalogue.pairing`); `CatalogueMapper` turns a pairing into the engine's camera and lens, filling unstated values from the generic floor and recording them (`EquipmentDetails`); `ManufacturerNames` and `Catalogue.localName` give a maker's own name for a shooting mode, focus mode or metering mode on one of its bodies (Phase 4 step 4), which `recommendation` adds to the engine's neutral output. Data: `resources/photography/catalogue/`. |
| `catalogue` | The catalogue's read-only API: `/manufacturers`, `/cameras`, `/lenses`. `CatalogueProperties`: the index to load and whether unverified entries are offered (refused in `prod`). |
| `equipment` | Saved kits (Phase 4 step 3): the `user_equipment` document, `/equipment` with owner-only lookups, limits and a per-user write allowance. `EquipmentResolver` turns every way of naming equipment (generic profile, values the user enters, a catalogue pair, a saved kit's parts) into the engine's camera and lens, and checks catalogue parts against what the server offers. `recommendation` uses it. |
| `history` | The user's history (Phase 7): listing analyses with cursor paging, notes, thumbnails kept with consent, saved recommendations (the server runs the engine and stores request and response as plain documents), favourites, feedback, and deletion (one, all), which unlinks `ai_usage`. `GET /scene-analyses/{id}` lives here; creating an analysis stays in `analysis`. Deletions are never rate-limited. |

| `knowledge` | The knowledge base (Phase 6, [KNOWLEDGE-BASE-DESIGN](KNOWLEDGE-BASE-DESIGN.md)): the source registry and Markdown guides in `resources/knowledge/`, loaded strictly at startup (`KnowledgeLibrary`, `GuideParser`); `Chunker` and `KnowledgeIngestor` keep `knowledge_chunks` in step with the guides, embedding only changed passages through the `EmbeddingProvider` interface; `KnowledgeRetriever` (in memory by default: cosine plus BM25, fused by reciprocal rank, [ADR-0010](adr/0010-in-memory-retrieval-first.md); or `AtlasKnowledgeRetriever` with `$vectorSearch` and `$search`, its indexes created by `AtlasSearchIndexes`, falling back to memory); `/knowledge` topics, guides, search and sources. Never produces camera settings. |

Feedback analytics (TDD §13) is not yet a separate module: feedback is stored with saved recommendations in `history`.

### Request pipeline

1. `CorrelationIdFilter`: assigns or accepts `X-Request-Id` and puts it in the logging MDC as `traceId`.
1. `TrustedProxyFilter` (only with `PROXY_SHARED_SECRET`): refuses `/api` requests without the proxy's secret header (403), and takes the client IP from `PROXY_CLIENT_IP_HEADER`. `/actuator/*` stays open for the platform's health check.
2. `RequestBodyLimitFilter`: rejects non-multipart bodies over 64 KB.
3. Spring Security: stateless; bearer JWT (ES256) for everything except the public auth endpoints and `/actuator/health`, `/actuator/info`.
4. Controller → service → repository.
5. Every error leaves through one format (§4).

### Error format

Every error is an RFC 9457 problem detail with SceneSense members: `code`, `timestamp`, `details` and `traceId` ([ADR-0003](adr/0003-problem-detail-errors.md), [API specification](API-SPECIFICATION.md#errors)). MVC errors go through `GlobalExceptionHandler`. Security and filter errors use `ProblemDetailWriter`, which writes the same shape. Stack traces and internal messages never reach clients.

### Configuration

Typed, validated `@ConfigurationProperties` per concern. An invalid value stops startup.

| Prefix | Class |
|---|---|
| `scenesense.jwt` | `JwtProperties` |
| `scenesense.auth` | `AuthProperties` |
| `scenesense.web` | `WebProperties` |
| `scenesense.rate-limit` | `RateLimitProperties` |
| `scenesense.mongodb` | `MongoProperties` |
| `scenesense.analysis` | `SceneAnalysisProperties` |
| `scenesense.equipment` | `EquipmentProperties` |
| `scenesense.catalogue` | `CatalogueProperties` |
| `scenesense.ai.openai` | `OpenAiProperties` |

| Profile | Purpose |
|---|---|
| `local` (default) | Ephemeral JWT keys allowed; refresh cookie not `Secure`, because Safari drops `Secure` cookies on `http://localhost` |
| `test` | Used by the test suites |
| `prod` | Trusts `X-Forwarded-*` from the load balancer, enables HSTS, hides health details. `ProductionSafetyCheck` refuses to start with any development-only setting, without an OpenAI key and model, or with a non-HTTPS `OPENAI_BASE_URL`. |

Environment variables are listed in [`.env.example`](../.env.example).

### Health

| Endpoint | Meaning |
|---|---|
| `/actuator/health/liveness` | The process is alive. Never depends on MongoDB. |
| `/actuator/health/readiness` | Ready for traffic. DOWN (503) when MongoDB is unreachable. |
| `/actuator/info` | Build information |

Other actuator endpoints are not exposed. If exposed later, they require the `ADMIN` role.

## 4. Frontend

```text
frontend/src/
├── app/                  Routes only: (auth)/login, (auth)/register, (app)/{home,analyze,learn,history,profile}, (app)/equipment/{new,edit}
├── features/<feature>/   Feature logic: api, hooks, schemas, components
├── components/{ui,layout,common}   shadcn/ui primitives, app shell, shared pieces
├── lib/api/              fetch client, ApiError, token store
├── lib/env.ts            Zod-validated public config
└── providers/            React Query provider, session-ended wiring
```

- **Data and state:** TanStack Query. The session (`["session"]`) is the current user, or `null` when signed out.
- **API client:**
  - attaches the in-memory access token;
  - parses problem details into `ApiError`;
  - on `TOKEN_EXPIRED`, refreshes once (single-flight within a tab, serialised across tabs with the Web Locks API) and retries;
  - validates every response body with Zod.
- **Route protection:** the `(app)` layout's `AuthGuard` restores the session from the refresh cookie and redirects signed-out visitors to `/login?returnTo=…`. This is UX only; the API enforces access on every request.
- **Forms:** React Hook Form with Zod schemas that mirror the API's rules. Server `VALIDATION_FAILED` details are mapped onto fields.
- **Rendering:** Next.js 16 with Cache Components. Routes are static shells, and the session-dependent UI renders in the browser.
- **Placeholders:** screens for later phases say which phase delivers them and never imitate working features.

### Scene analysis (Phase 3)

`features/analysis` holds the client side of visual intelligence:

- `schemas.ts`: Zod schemas for the API response, mirroring `scene-facts.v1`; a test compares them with the backend's JSON Schema.
- `api.ts`: the multipart upload.
- `hooks.ts`: `useAnalyzeFrame`, a mutation with no retries (each attempt is a paid model call) that owns an `AbortController`.
- `analysis-errors.ts` and `labels.ts`: error → message and actions, enum → display name. Pure functions; no copy decisions in components.
- `components/`: the description form, progress, error panel and results view.

`SceneAnalyzer` composes the flow: camera → review → analysing → results or error. The frame stays in page memory throughout; there is no results route until history (Phase 7) can load an analysis by id. Locally, the `/api` rewrite's timeout is raised to 200 s (`next.config.ts`).

### Recommendations (Phase 5)

`features/recommendations` shows the engine's results; it calculates nothing itself.

- `schemas.ts`, `api.ts`, `hooks.ts`: the recommendation, intents and generic profiles, with Zod-validated responses.
- `equipment.ts`: the equipment choice (a generic profile, the user's own camera and lens, or a lens of a saved kit), the own-gear form schemas and conversions, and the choice's storage in this browser (`localStorage`, key `scenesense.equipment.v1`).
- `forms.ts`, `stops.ts`, `labels.ts`: meter-reading and focal-length input, nominal camera values for pickers, display names.
- `components/`: `RecommendationPanel` (on the results screen: equipment, intent, focal length, results, meter reading), `RecommendationView` (settings with status and evidence badges, explanations, shutter floor, alternatives, notices), `MeterReadingForm`.

### Learning Centre (Phase 6)

On the backend, Ask SceneSense goes through `AnswerProvider` (in `knowledge`; `OpenAiAnswerProvider` in `ai`, or `NOT_CONFIGURED` without a key). `KnowledgeService.ask` retrieves passages, calls the provider, and keeps only paragraphs that cite passages it sent.

`features/learn` shows the knowledge base. Guides explain; settings come only from the engine.

- `schemas.ts`, `api.ts`, `hooks.ts`: topics, a guide, search and related reading, with Zod-validated responses. Guides are kept for 30 minutes, since they change only with a deploy. Search runs only for 2–200 characters and leaves out an empty `topic`.
- `components/`:
  - `LearnScreen` (`/learn`, `/learn?q=…`): search, results with the keyword-only note, a link to Ask SceneSense, and topic cards.
  - `AskScreen` (`/learn/ask`): a question sent as a TanStack Query mutation, so it runs only when asked and is never cached or put in the address. It shows cited paragraphs with numbered sources linking to guide sections, a notice for unreviewed guides, and "not covered" with a search link.
  - `GuideScreen` (`/learn/guide?slug=…#section`): sections with anchors, a contents list and sources. It scrolls to the section once the guide has loaded.
  - `LearnMoreLinks`: under each setting in `RecommendationView`.
  - `RelatedReading`: on the results and saved-settings screens. It shows nothing while loading or on error.
  - `DraftBadge`: "Not yet reviewed".

### Saved equipment (Phase 4 step 3)

`features/equipment` holds the catalogue and kit screens. Specifications come from the backend's catalogue; the app only shows them.

`features/history` holds History (Phase 7): the list (`/history`, cursor paging with TanStack Query's infinite queries), an analysis (`/history/analysis?id=`), a saved recommendation (`/history/saved?id=`) and a comparison of two (`/history/compare?a=&b=`, from the pure `compare.ts`); notes, stars, feedback and deletion; Save on the results screen; and Home's recent scenes. Both detail routes take a query parameter so they stay static. Thumbnails need the bearer token, so `apiRequest` can return a Blob and `BlobImage` shows it through an object URL that lives as long as the image element. The thumbnail itself is made in the browser (`makeThumbnail` in `features/camera/capture.ts`) from the frame already in memory, only when the user ticks the box. The scene facts layout (`SceneFactsView`) is shared by the Analyzer's results and the analysis screen.

- `schemas.ts`, `api.ts`, `hooks.ts`: manufacturers, cameras, lenses that fit a body, entry details (sources and verification), and the user's kits, with Zod-validated responses. A kit's user-entered values are normalised from the server's nullable shape to the app's own. Kits are per account; sign-out clears the query cache.
- `kit.ts`: a kit being edited (draft), what's missing, the request body, a saved kit back to a draft, and where a save error belongs.
- `choice.ts`: which equipment the results screen uses (the remembered choice if still usable, else the default kit's first usable lens), the picker's values, and recognising a saved choice that has gone stale (then forgotten).
- `move.ts`: when to offer moving browser gear to the account, and the kit it saves.
- `components/`: `KitEditor` (manufacturer → camera → lenses that fit, or the user's own values), `MyEquipment` (Profile), `EquipmentPicker` (results screen), `MoveBrowserGear` (Home and Profile), verification badges and source links, and the Add and Edit screens. `/equipment/edit?id=…` takes the kit id as a query parameter so the route stays a static shell.

### Camera (Phase 2)

`features/camera` keeps the parts separate. `use-camera.ts` owns the `MediaStream` lifecycle. `capture.ts` turns a video frame into an analysis JPEG. `media.ts` wraps the MediaDevices API. `camera-errors.ts` classifies failures and holds the user-facing copy. The screen component only chooses what to show. Decisions are in [PHASE-2-PLAN](PHASE-2-PLAN.md#2-decisions) and [ADR-0006](adr/0006-client-side-frame-capture.md).

```mermaid
stateDiagram-v2
    [*] --> idle
    idle --> starting: Start camera
    starting --> live: stream opened
    starting --> error: denied / not found / busy / insecure
    live --> idle: close, capture, leave screen
    live --> paused: page hidden
    live --> starting: switch camera
    live --> error: track ended by device
    paused --> starting: Resume
    error --> starting: Try again
```

- **Starting the camera:** only on a user tap. Every exit from `live` stops all tracks.
- **Capture:** the frame is scaled to at most 1536 px on the long edge and encoded as JPEG of at most 1.5 MB, with no EXIF. It is held in memory as a `Blob` until Phase 3 uploads it.

## 5. Security summary

| Concern | Approach |
|---|---|
| Passwords | Argon2id via `DelegatingPasswordEncoder` (upgradable). 12–128 Unicode characters; email or display name rejected as the password. |
| Access tokens | ES256 JWT, 15 min, held in browser memory only |
| Refresh tokens | 256-bit random value. Stored only as SHA-256. Rotated on every use; replaying a rotated token revokes the whole family. httpOnly, Secure (prod), SameSite=Strict, `Path=/api/v1/auth`, 14 days. |
| CSRF | Only the refresh and logout endpoints are cookie-authenticated, and SameSite=Strict keeps the cookie off cross-site requests. Everything else uses bearer tokens. |
| Account discovery | Registration answers 202 whether or not the email exists. Login gives one error for unknown email and wrong password, with equal hashing cost on both paths. |
| Rate limiting | Login per IP and per email; register per IP; refresh per IP. Bucket4j in memory, **per instance**: with N instances, the effective limit is up to N times higher until a shared (Redis) implementation of `RateLimiter` is added. |
| Headers | API: `nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`, `CSP: default-src 'none'`, HSTS in prod. Web: `nosniff`, `DENY`, `strict-origin-when-cross-origin`, `Permissions-Policy: camera=(self)`. |
| Camera | Requires a secure context. Starts only on a user tap; stops on close, capture, leaving the screen and page hide. Captured frames stay in memory and carry no EXIF. |
| Scene analysis | JPEG only, sniffed from the bytes; size and dimensions checked before decoding; fully decoded so corrupt files are refused. 30 analyses per user per hour. Images are sent to OpenAI with `store: false` and never stored by SceneSense. The photographer's description is delimited and treated as untrusted by the prompt. |
| Secrets | Environment variables locally; AWS Secrets Manager in AWS (Phase 1b). None in frontend code. |

## 6. Deployment (target)

- **AWS (Phase 1b):** CloudFront in front of two origins: the Next.js server for pages, and an ALB with the API on ECS for `/api/*`. MongoDB Atlas for the database; Secrets Manager for credentials.
- **Container images:** `backend/Dockerfile` and `frontend/Dockerfile` (Next.js standalone output).
- **Not yet verified:** the images have not been built in the Phase 1 development environment, which had no Docker access.
