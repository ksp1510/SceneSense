# SceneSense

An AI-powered photography assistant. The phone camera observes a scene; SceneSense recommends settings for the user's separate DSLR or mirrorless camera and explains why.

**Status:** Phase 1 (foundation) is complete: accounts, sessions, error handling, health checks and the app shell. Camera capture, scene analysis and recommendations arrive in Phases 2–5 ([roadmap](docs/IMPLEMENTATION-ROADMAP.md)).

## Stack

| Part | Technology |
|---|---|
| Frontend | Next.js 16 · React 19 · TypeScript · Tailwind CSS 4 · shadcn/ui · TanStack Query · React Hook Form · Zod |
| Backend | Java 21 · Spring Boot 4.1 · Spring Security (OAuth2 Resource Server, ES256 JWT) · Spring Data MongoDB |
| Data | MongoDB (Atlas; `mongodb-atlas-local` for development) |
| Later phases | OpenAI Responses API (vision, structured outputs), RAG on Atlas Vector Search, AWS |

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

The `local` profile signs JWTs with a throwaway key, so restarting the API signs everyone out. To keep sessions across restarts, run `make jwt-keys` and set `JWT_PRIVATE_KEY` / `JWT_PUBLIC_KEY`.

## Tests

```bash
make test        # backend unit + integration, frontend
make lint        # Spotless, ESLint, TypeScript, Prettier
```

The backend integration tests start MongoDB with Testcontainers. Without Docker, point `SCENESENSE_TEST_MONGODB_URI` at a disposable MongoDB; the tests wipe the `users` and `refresh_tokens` collections in the `scenesense_test` database. See [docs/TESTING-STRATEGY.md](docs/TESTING-STRATEGY.md).

## Documents

| Document | Purpose |
|---|---|
| [docs/PROJECT-INSTRUCTIONS.md](docs/PROJECT-INSTRUCTIONS.md) | Engineering instructions and standards |
| [docs/PRD.md](docs/PRD.md) | Product requirements |
| [docs/TDD.md](docs/TDD.md) | Technical design |
| [docs/CREATIVE-INTENT-BALANCED.md](docs/CREATIVE-INTENT-BALANCED.md) | Balanced (default) creative intent |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | How the system is built today |
| [docs/API-SPECIFICATION.md](docs/API-SPECIFICATION.md) | Endpoints and error codes |
| [docs/DATABASE-SCHEMA.md](docs/DATABASE-SCHEMA.md) | Collections and indexes |
| [docs/UI-DESIGN-GUIDE.md](docs/UI-DESIGN-GUIDE.md) | Visual design (provisional) |
| [docs/TESTING-STRATEGY.md](docs/TESTING-STRATEGY.md) | Test suites and how to run them |
| [docs/IMPLEMENTATION-ROADMAP.md](docs/IMPLEMENTATION-ROADMAP.md) | Phases, status, open decisions |
| [docs/AI-PROMPTS.md](docs/AI-PROMPTS.md) · [docs/KNOWLEDGE-BASE-DESIGN.md](docs/KNOWLEDGE-BASE-DESIGN.md) | Stubs for Phases 3 and 6 |
| [docs/adr/](docs/adr/) | Architecture decision records |
| [docs/PHASE-1-PLAN.md](docs/PHASE-1-PLAN.md) | Phase 1 plan |
| [CHANGELOG.md](CHANGELOG.md) | Changes |
