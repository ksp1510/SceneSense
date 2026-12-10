# ADR-0004: MongoDB Atlas local image for development

**Status:** Accepted, 2026-12-10 · **Decision D7** in the Phase 1 plan

## Context

Production uses MongoDB Atlas. Phase 6 needs vector search for retrieval, and plain `mongo` images do not provide Atlas Vector Search.

## Decision

- **Local development:** `mongodb/mongodb-atlas-local:8.0` via `infra/docker-compose.yml`.
- **Staging and production:** Atlas.
- **Integration tests:** Testcontainers with `mongo:8.0`, which is enough for Phase 1 features. Phase 6 tests that need vector search will switch to the Atlas local image.
- **Machines without Docker:** integration tests can target any disposable MongoDB through `SCENESENSE_TEST_MONGODB_URI`.

## Consequences

- No database switch is needed when RAG arrives.
- The local connection string needs `directConnection=true`.
