# ADR-0010: Retrieve knowledge in memory first, Atlas Vector Search later

**Status:** Accepted (2026-12-20, Phase 6 step 6a). Amends [ADR-0004](0004-atlas-local-for-development.md).

## Context

Phase 6 adds retrieval over the knowledge base ([PHASE-6-PLAN](../PHASE-6-PLAN.md)). ADR-0004 assumed Atlas Vector Search everywhere, with `mongodb/mongodb-atlas-local` for development. In practice:

- the development machine runs MongoDB 7 community without Docker, so neither `$vectorSearch` nor Atlas Search is available locally or in the integration tests;
- the first corpus is SceneSense's own guides: hundreds of passages, not millions;
- the free Atlas tier allows three search or vector indexes in total.

## Decision

- Retrieval sits behind a `KnowledgeRetriever` interface. Callers never learn which implementation answered (K7).
- The default, `KNOWLEDGE_RETRIEVER=memory`, loads every passage from `knowledge_chunks` at startup and ranks in the JVM:
  - cosine similarity over embeddings;
  - BM25 over words;
  - the two rankings fused by reciprocal rank (k = 60).
- Without an embedding, a passage or a query falls back to keyword matching only, and the API says so (`mode: KEYWORD_ONLY`).
- Embeddings are stored in MongoDB with each passage, so changing the retriever needs no re-embedding.
- An Atlas implementation (`KNOWLEDGE_RETRIEVER=atlas`) was added in step 6d: `$vectorSearch` plus `$search`, fused the same way. It keeps the in-memory copy as a fallback for when Atlas can't search, so memory use is the same in both modes until that fallback is dropped.

## Consequences

- Retrieval works and is tested on any MongoDB, including the CI service and local MongoDB 7.
- Memory use grows with the corpus: 1,536 doubles per passage is about 12 KB, so 1,000 passages take about 12 MB. Move to Atlas well before that matters.
- Every API instance holds its own copy and reloads it at startup. A guide change already needs a deploy ([ADR-0009](0009-catalogue-in-repo-files.md) applies to guides too), so nothing goes stale between deploys.
- ADR-0004's plan that "Phase 6 tests that need vector search will switch to the Atlas local image" no longer applies to 6a–6c. Step 6d checked the Atlas retriever against a real Atlas cluster (PHASE-6-PLAN, step 6d as built); CI covers its pipelines, fusion and fallback without Atlas.
