# ADR-0009: Keep the camera and lens catalogue in versioned repo files

**Status:** Accepted (2026-12-18, Phase 4). Replaces the `camera_models` and `lenses` collections sketched in [TDD §9](../TDD.md#9-database-design).

## Context

Phase 4 adds a catalogue of camera bodies, lenses and mounts. PROJECT-INSTRUCTIONS §5 forbids invented specifications and requires a source URL and verification status for every value. The owner decided that the specifications come from manufacturer pages and manuals: Claude drafts each entry from fetched pages, and the owner verifies it ([PHASE-4-PLAN](../PHASE-4-PLAN.md) D1).

The TDD sketched the catalogue as MongoDB collections. The catalogue is:
- small (hundreds of entries);
- read-only at run time;
- the same for every user;
- changed only by people checking manufacturer documents.

## Decision

- The catalogue is JSON under `backend/src/main/resources/photography/catalogue/`. `index.v1.json` lists the mount file and one camera file and one lens file per manufacturer. It's loaded strictly at startup, like the intents and generic profiles: an unknown field, a missing field, an uncited or unlisted source, an unknown mount or a duplicate id stops the application.
- It's served from memory by the `catalogue` module's read-only API.
- Each user's saved equipment (Phase 4 step 3) goes in MongoDB and refers to catalogue entries by id.
- Entries are retired, never deleted, so saved equipment keeps working.
- `scenesense.catalogue.index` (`CATALOGUE_INDEX`) can point at another index. The tests use it for an example catalogue.

## Consequences

- **Review:** every specification change is a pull request, reviewable against the cited source, with history in git.
- **No import step:** no admin tooling and no drift between environments.
- **Deploying:** a catalogue change needs an API deploy. That's acceptable at this size and rate of change.
- **Scale:** if the catalogue grows to thousands of entries or needs editing outside pull requests, it can move to MongoDB behind the same `Catalogue` type.
