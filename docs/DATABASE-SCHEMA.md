# SceneSense Database Schema

**Database:** MongoDB 8 (Atlas in staging/production, `mongodb-atlas-local` for development).
**Status:** Phase 1 collections. Later collections (`camera_models`, `lenses`, `user_equipment`, `scene_analyses`, `knowledge_documents`) are sketched in [TDD §9](TDD.md#9-database-design) and specified here when built.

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
