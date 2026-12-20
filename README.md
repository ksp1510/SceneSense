# SceneSense

An AI-powered photography assistant. The phone camera observes a scene; SceneSense recommends settings for the user's separate DSLR or mirrorless camera and explains why.

**Status:**
- **Done:** Phases 1–3. That's accounts, sessions, error handling and health checks; the Scene Analyzer's live camera and still-frame capture; and AI scene analysis.
- **Phase 5:** the deterministic settings engine, with camera settings on the results screen for all nine creative intents, a generic equipment profile or your own camera and lens, and exact values from your camera's meter reading. The intents' values are provisional rules of thumb, pending review.
- **Phase 4, steps 1–2:** the camera and lens catalogue's structure, checks and read API. Step 2 has drafted 21 cameras, 18 lenses and 9 mounts from manufacturer pages, all unverified, so production offers none until the owner verifies them. Step 3 adds saved equipment: kits of a camera and lenses from the catalogue or entered by hand, managed in Profile, chosen on the results screen, and offered after registration. Step 4 shows the camera maker's own names for shooting, focus and metering modes on catalogue cameras (drafted, awaiting verification).
- **Phase 7:** History: past analyses with notes, thumbnails kept only with consent, saved settings with stars and feedback, side-by-side comparison of two saved settings, and deletion of one or all.
- **Deployment:** running on free plans (Vercel, Render, MongoDB Atlas); setup in [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md).

See the [roadmap](docs/IMPLEMENTATION-ROADMAP.md).

## Stack

| Part | Technology |
|---|---|
| Frontend | Next.js 16 · React 19 · TypeScript · Tailwind CSS 4 · shadcn/ui · TanStack Query · React Hook Form · Zod |
| Backend | Java 21 · Spring Boot 4.1 · Spring Security (OAuth2 Resource Server, ES256 JWT) · Spring Data MongoDB |
| Data | MongoDB (Atlas; `mongodb-atlas-local` for development) |
| AI | OpenAI Responses API (vision, Structured Outputs) |
| Hosting | Vercel, Render and MongoDB Atlas free plans ([ADR-0008](docs/adr/0008-free-tier-hosting.md)); AWS later |
| Later phases | RAG on Atlas Vector Search |

## Run it locally

Requirements: Java 21, Node.js ≥ 22.12, and Docker (for MongoDB). Without Docker, any local MongoDB works; set `MONGODB_URI`.

1. Copy the configuration template. The defaults work as they are.

   ```bash
   cp .env.example .env
   ```

2. Start MongoDB on `localhost:27017`.

   ```bash
   make up
   ```

3. Install the frontend dependencies (first run only).

   ```bash
   (cd frontend && npm install)
   ```

4. Start the API on `:8080` and the web app on `http://localhost:3000`.

   ```bash
   make dev
   ```

Open http://localhost:3000, create an account, and sign in.

**Scene analysis** needs an OpenAI key: set `OPENAI_API_KEY` and `OPENAI_MODEL` (a vision model with Structured Outputs) in `.env`. Without them the app runs, and analysis answers `503 ANALYSIS_UNAVAILABLE`. See [docs/AI-PROMPTS.md](docs/AI-PROMPTS.md#model-configuration).

**Camera on a phone:** browsers allow the camera only over HTTPS or on `localhost`, so `http://<laptop-ip>:3000` won't work. On Android, run `adb reverse tcp:3000 tcp:3000` and open `http://localhost:3000` on the phone. iOS needs real HTTPS, such as a tunnel. See the [device checklist](docs/PHASE-2-PLAN.md#4-device-test-checklist-owner).

The `local` profile signs JWTs with a throwaway key, so restarting the API signs everyone out. To keep sessions across restarts, run `make jwt-keys` and set `JWT_PRIVATE_KEY` / `JWT_PUBLIC_KEY`.

## Tests

```bash
make test        # backend unit + integration, frontend
make lint        # Spotless, ESLint, TypeScript, Prettier
make test-e2e    # Playwright browser tests (builds the web app first)
```

The backend integration tests start MongoDB with Testcontainers. Without Docker, point `SCENESENSE_TEST_MONGODB_URI` at a disposable MongoDB; the tests wipe the `users`, `refresh_tokens`, `scene_analyses` and `ai_usage` collections in the `scenesense_test` database. See [docs/TESTING-STRATEGY.md](docs/TESTING-STRATEGY.md).

## Documents

| Document | Purpose |
|---|---|
| [docs/PROJECT-INSTRUCTIONS.md](docs/PROJECT-INSTRUCTIONS.md) | Engineering instructions and standards |
| [docs/PRD.md](docs/PRD.md) | Product requirements |
| [docs/TDD.md](docs/TDD.md) | Technical design |
| [docs/CREATIVE-INTENT-BALANCED.md](docs/CREATIVE-INTENT-BALANCED.md) | Balanced (default) creative intent |
| [docs/CREATIVE-INTENTS.md](docs/CREATIVE-INTENTS.md) | The other seven creative intents and the engine settings they use |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | How the system is built today |
| [docs/API-SPECIFICATION.md](docs/API-SPECIFICATION.md) | Endpoints and error codes |
| [docs/DATABASE-SCHEMA.md](docs/DATABASE-SCHEMA.md) | Collections and indexes |
| [docs/UI-DESIGN-GUIDE.md](docs/UI-DESIGN-GUIDE.md) | Visual design (provisional) |
| [docs/TESTING-STRATEGY.md](docs/TESTING-STRATEGY.md) | Test suites and how to run them |
| [docs/IMPLEMENTATION-ROADMAP.md](docs/IMPLEMENTATION-ROADMAP.md) | Phases, status, open decisions |
| [docs/AI-PROMPTS.md](docs/AI-PROMPTS.md) | Scene-analysis prompt, output schema, validation, model configuration |
| [docs/KNOWLEDGE-BASE-DESIGN.md](docs/KNOWLEDGE-BASE-DESIGN.md) | Knowledge base: sources and permission, guide format, ingestion, retrieval |
| [docs/KNOWLEDGE-REVIEW-CHECKLIST.md](docs/KNOWLEDGE-REVIEW-CHECKLIST.md) | How the owner reviews the draft guides |
| [docs/adr/](docs/adr/) | Architecture decision records |
| [docs/PHASE-1-PLAN.md](docs/PHASE-1-PLAN.md) · [docs/PHASE-2-PLAN.md](docs/PHASE-2-PLAN.md) | Phase plans and decisions |
| [CHANGELOG.md](CHANGELOG.md) | Changes |
