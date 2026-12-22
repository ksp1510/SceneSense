# SceneSense Database Schema

**Database:** MongoDB 8 (Atlas in staging/production, `mongodb-atlas-local` for development).
**Status:** Phase 1 and Phase 3 collections. Later collections (`camera_models`, `lenses`, `user_equipment`, `knowledge_documents`) are sketched in [TDD §9](TDD.md#9-database-design) and specified here when built.

Indexes are created explicitly at startup by `IndexInitializer`. Spring Data's automatic index creation is off, so this file is the complete index list.

## users

| Field | Type | Notes |
|---|---|---|
| `_id` | ObjectId | |
| `email` | string | Trimmed, Unicode NFC, lower-case. Unique. |
| `passwordHash` | string | `{argon2}$argon2id$…` (delegating encoder prefix) |
| `displayName` | string | ≤ 60 characters |
| `roles` | string[] | `USER`, `ADMIN`, `CONTENT_MANAGER`. New accounts get `USER`. |
| `preferences.experienceLevel` | string | `BEGINNER` (default), `INTERMEDIATE`, `ADVANCED`, `PROFESSIONAL` |
| `preferences.preferredUnits` | string | `METRIC` (default), `IMPERIAL` |
| `status` | string | `ACTIVE`, `DISABLED`. Disabled accounts cannot sign in or refresh, and their access tokens stop working. |
| `createdAt`, `updatedAt` | date | Set by auditing, from the application clock |
| `version` | long | Optimistic locking |

| Index | Keys | Options |
|---|---|---|
| `ux_users_email` | `{ email: 1 }` | unique |

## refresh_tokens

One document per issued refresh token. The token itself is never stored.

| Field | Type | Notes |
|---|---|---|
| `_id` | ObjectId | |
| `tokenHash` | string | Hex SHA-256 of the token. Unique. |
| `userId` | string | |
| `familyId` | string (UUID) | Starts at login; shared by all rotations of that login |
| `createdAt` | date | |
| `expiresAt` | date | `createdAt + JWT_REFRESH_TTL` (14 days). Each rotation starts a new 14-day window. |
| `revokedAt` | date \| null | |
| `revocationReason` | string \| null | `ROTATED`, `LOGOUT`, `REUSE_DETECTED`, `ACCOUNT_UNAVAILABLE` |
| `replacedBy` | string \| null | `_id` of the successor token |
| `userAgent` | string \| null | Truncated to 200 characters; for future session management |

| Index | Keys | Options |
|---|---|---|
| `ux_refresh_tokens_token_hash` | `{ tokenHash: 1 }` | unique |
| `ix_refresh_tokens_family` | `{ familyId: 1 }` | |
| `ix_refresh_tokens_user` | `{ userId: 1 }` | |
| `ttl_refresh_tokens_expires_at` | `{ expiresAt: 1 }` | TTL, `expireAfterSeconds: 0`. MongoDB deletes expired records (the TTL monitor runs about every 60 s). |

### Rotation and reuse detection

1. **Rotate atomically.** Refresh runs one `findAndModify`: match `{ tokenHash, revokedAt: null, expiresAt > now }`, and set `revokedAt` with `revocationReason: ROTATED`. Of two concurrent requests presenting the same token, only one succeeds.
2. **Handle a rejected token.** If no document matched but the token exists with reason `ROTATED`, it was replayed. Every unrevoked token in its family is revoked with `REUSE_DETECTED`, and a warning is logged.
3. **Issue the successor.** The successor token is inserted in the same family, and `replacedBy` is set on the old one.

**Open item:** there is no absolute family lifetime yet, so a session that refreshes at least every 14 days never expires. Decide on a cap (for example 90 days) before production.

## scene_analyses

One document per successful analysis (Phase 3). **The captured frame is never stored**: only its type, dimensions and size, plus a small thumbnail when the user chose to keep one for that analysis (Phase 7, PHASE-7-PLAN H4).

| Field | Type | Notes |
|---|---|---|
| `_id` | ObjectId | |
| `userId` | string | Owner. Every read is filtered by it. |
| `createdAt` | date | From the application clock |
| `facts` | object | `SceneFacts`, as returned by the model and validated (see [AI-PROMPTS](AI-PROMPTS.md#scene-facts-schema)) |
| `additionalContext` | string \| null | The photographer's description, trimmed, ≤ 500 characters |
| `image.mimeType` | string | Always `image/jpeg` |
| `image.width`, `image.height` | int | Pixels |
| `image.bytes` | long | Upload size |
| `provider` | string | `openai` |
| `model` | string | The model the provider reports having used (may be a dated snapshot) |
| `promptVersion` | string | e.g. `scene-analysis.v1` |
| `schemaVersion` | string | e.g. `scene-facts.v1` |
| `providerResponseId` | string \| null | OpenAI response id, for support. Never returned to clients. |
| `note` | string \| null | The user's note, ≤ 1,000 characters (Phase 7) |
| `thumbnail` | object \| null | Only with consent: `{ mimeType: "image/jpeg", width, height, bytes, data: BinData }`, ≤ 320 px and 40 KB. Left out of list queries. |
| `updatedAt` | date \| null | Last note or thumbnail change |

| Index | Keys | Options |
|---|---|---|
| `ix_scene_analyses_user_created` | `{ userId: 1, createdAt: -1 }` | |

Kept until the user deletes it (PHASE-7-PLAN H7). Deleting an analysis removes it with its `saved_recommendations`; its `ai_usage` records stay with `analysisId` set to null. "Delete all history" does the same for every analysis of the user.

## saved_recommendations

Recommendations the user chose to keep (Phase 7, PHASE-7-PLAN H2). Request and response are stored as plain documents, exactly as sent and returned, so later API changes can't alter them.

| Field | Type | Notes |
|---|---|---|
| `_id` | ObjectId | |
| `userId` | string | Owner. Every read and write is filtered by it. |
| `sceneAnalysisId` | string | The analysis it belongs to (same owner) |
| `request` | object | The `POST /recommendations` body as sent |
| `response` | object | The engine's response when saved |
| `intent`, `engineVersion` | string | From the response |
| `intentVersion`, `heuristicsVersion` | int | From the response |
| `equipmentLabel` | string | "camera with lens", from the response |
| `favourite` | bool | |
| `feedback` | object \| null | `{ outcomes: [string], comment: string \| null, updatedAt }`; stored for review only |
| `createdAt`, `updatedAt` | date | |

| Index | Keys | Options |
|---|---|---|
| `ix_saved_recommendations_user_analysis` | `{ userId: 1, sceneAnalysisId: 1, createdAt: -1 }` | |
| `ix_saved_recommendations_user_favourite` | `{ userId: 1, favourite: 1, createdAt: -1 }` | |

At most 50 per analysis. No images; no personal data beyond the gear the user entered.

## user_equipment

The user's saved kits (Phase 4 step 3, [PHASE-4-PLAN §14](PHASE-4-PLAN.md#14-step-3-plan-saved-equipment-approved-2026-12-18)). Catalogue parts are stored by id, never as copied values, so corrections to the catalogue reach every kit.

| Field | Type | Notes |
|---|---|---|
| `_id` | ObjectId | |
| `userId` | string | Owner. Every read and write is filtered by it. |
| `nickname` | string | Trimmed, ≤ 40 characters |
| `nicknameKey` | string | `nickname` lower-cased, for uniqueness per user |
| `camera.catalogueId` | string \| null | A catalogue body, or null when `userEntered` is set |
| `camera.userEntered` | object \| null | The values a user enters for a camera (as in `POST /recommendations`) |
| `lenses[]` | array | 1–10 items, each `{ catalogueId, userEntered }` like `camera` |
| `defaultKit` | bool | At most one `true` per user |
| `catalogueVersionAtSave` | int | The catalogue index version when last saved, for support |
| `createdAt`, `updatedAt` | date | From the application clock |

| Index | Keys | Options |
|---|---|---|
| `ux_user_equipment_user_nickname` | `{ userId: 1, nicknameKey: 1 }` | unique |
| `ux_user_equipment_user_default` | `{ userId: 1 }` | unique, partial on `defaultKit: true` |

Deleting a kit removes the document. A kit holds no images or personal data beyond the gear.

## ai_usage

One document per AI request, successful or not, for usage and cost tracking. Written on a best-effort basis: a failure to write it is logged and does not fail the analysis.

| Field | Type | Notes |
|---|---|---|
| `_id` | ObjectId | |
| `userId` | string \| null | Null for knowledge ingestion at startup |
| `operation` | string | `SCENE_ANALYSIS`; `EMBEDDING` (knowledge base: ingestion with no `userId`, or a search query with the searching user); or `KNOWLEDGE_ANSWER` (an Ask SceneSense answer; the question itself is never stored) |
| `outcome` | string | `SUCCESS`, `REFUSED`, `INCOMPLETE`, `INVALID_OUTPUT`, `TIMEOUT`, `UNAVAILABLE` |
| `provider`, `model` | string \| null | Null when the provider never answered |
| `inputTokens`, `outputTokens` | long | 0 when the provider never answered |
| `estimatedCostUsd` | decimal \| null | From `OPENAI_PRICE_*`; null when prices aren't configured. Never guessed. |
| `latencyMs` | long | Including retries |
| `attempts` | int | HTTP attempts, including retries; 0 when none was made |
| `analysisId` | string \| null | The stored analysis, for a successful `SCENE_ANALYSIS`; null for `EMBEDDING` and `KNOWLEDGE_ANSWER` |
| `createdAt` | date | |

Requests refused before reaching the provider (validation, rate limit, analysis not configured) are not recorded.

| Index | Keys | Options |
|---|---|---|
| `ix_ai_usage_user_created` | `{ userId: 1, createdAt: -1 }` | |
| `ix_ai_usage_created` | `{ createdAt: -1 }` | |

## knowledge_chunks

Searchable passages of the knowledge base's guides (Phase 6, [KNOWLEDGE-BASE-DESIGN](KNOWLEDGE-BASE-DESIGN.md)). Rebuilt from the guide files at startup: never edited directly, and holding no user data.

| Field | Type | Notes |
|---|---|---|
| `_id` | string | `guideSlug#anchor#n`, stable across ingestions |
| `sourceId` | string | The guide's own source in `knowledge/sources.v1.json` |
| `guideSlug`, `guideVersion` | string, int | |
| `heading`, `anchor` | string | For links to the section |
| `text` | string | The passage as plain text |
| `tags` | object | `topics`, `settings`, `intents`, `scenes`, `challenges` (enum names) |
| `status` | string | `DRAFT` or `REVIEWED`, from the guide |
| `contentHash` | string | SHA-256 of heading and text; a change means a new embedding |
| `embedding` | double[] \| null | Null without an OpenAI key, or until embedded |
| `embeddingModel` | string \| null | The configured model the embedding came from; a different model re-embeds |
| `ingestedAt` | date | |

| Index | Keys | Options |
|---|---|---|
| `knowledge_vector`, `knowledge_text` (Atlas search indexes) | Only with `KNOWLEDGE_RETRIEVER=atlas`: a vector index on `embedding` (filters `status`, `tags.topics`) and a full-text index on `heading` and `text`. Created by the API at startup when missing; definitions in `backend/src/main/resources/knowledge/atlas/` |
| `ix_knowledge_chunks_guide` | `{ guideSlug: 1, anchor: 1 }` | |

Atlas vector and search indexes are added in step 6d.
