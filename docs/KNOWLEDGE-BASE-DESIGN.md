# SceneSense Knowledge Base Design

**Status:** Stub. The proposed design is in [PHASE-6-PLAN](PHASE-6-PLAN.md); this page is written from it as Phase 6 is built.

To be documented here:

- Source registry and licensing status per source. Nothing is ingested without confirmed permission ([TDD §8.5](TDD.md#85-copyright-and-source-management)).
- Ingestion pipeline: extraction, cleaning, semantic chunking, embeddings.
- Chunk metadata ([TDD §8.3](TDD.md#83-document-metadata)).
- Retrieval: Atlas Vector Search plus keyword search, manufacturer and model filters, and ranking that puts official documentation first.
- Attribution shown in the UI.

**Decided in Phase 1:** local development uses `mongodb/mongodb-atlas-local`, so vector search works without a database switch ([ADR-0004](adr/0004-atlas-local-for-development.md)).
