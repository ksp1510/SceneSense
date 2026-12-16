# SceneSense API Specification

**Base URL:** `/api/v1` (same origin as the web app)
**Version:** Phase 3. Endpoints for later phases are listed in [TDD §10](TDD.md#10-rest-api-design) and are added here as they are built.

## Conventions

- **Format:** JSON request and response bodies; UTF-8.
- **Authentication:** `Authorization: Bearer <access token>` unless an endpoint is marked public.
- **Correlation:** every response carries `X-Request-Id`. A client may send its own value (8–64 characters from `A–Z a–z 0–9 . _ -`), and it is echoed back.
- **Body size:** at most 64 KB for non-multipart bodies; multipart uploads are limited per endpoint.
- **Timestamps:** ISO 8601, UTC.

## Authentication

### POST /auth/register (public)

Request:

```json
{ "email": "ada@example.com", "password": "correct horse battery", "displayName": "Ada" }
```

| Field | Rules |
|---|---|
| `email` | Required, valid email, ≤ 254 characters. Stored trimmed, NFC-normalised and lower-cased. |
| `password` | 12–128 characters (Unicode code points). Must not equal the email, its local part or the display name. Must not be one repeated character. |
| `displayName` | Required, ≤ 60 characters |

Response:

- **202 Accepted**, no body. The response is the same whether or not an account already exists for the email, so registration cannot be used to discover accounts. An existing account is never modified. The client signs in next.

Errors: `VALIDATION_FAILED`, `REGISTRATION_DISABLED` (403), `RATE_LIMITED`.

### POST /auth/login (public)

Request: `{ "email": "…", "password": "…" }`

Response **200**, with `Cache-Control: no-store`:

```json
{
  "accessToken": "eyJ…",
  "tokenType": "Bearer",
  "expiresIn": 900,
  "user": { "id": "…", "email": "ada@example.com", "displayName": "Ada", "roles": ["USER"],
            "preferences": { "experienceLevel": "BEGINNER", "preferredUnits": "METRIC" },
            "createdAt": "2026-12-10T15:50:39.463Z" }
}
```

It also sets the refresh cookie:

```
Set-Cookie: ss_rt=<token>; Path=/api/v1/auth; Max-Age=1209600; HttpOnly; Secure; SameSite=Strict
```

`Secure` is omitted only in the `local` profile.

Errors:

- `INVALID_CREDENTIALS` (401): unknown email, wrong password or disabled account, with one message for all three.
- `VALIDATION_FAILED`
- `RATE_LIMITED` (429, with `Retry-After`)

### POST /auth/refresh (public, cookie)

Uses the `ss_rt` cookie. On success, returns the same body as login and sets a **new** cookie; the presented token is revoked.

Errors:

- `TOKEN_INVALID` (401): missing, unknown, expired or revoked token. The cookie is cleared.
  - Presenting a token that was already rotated revokes every token in its family, which signs out every device that shares that login.
- `RATE_LIMITED`: the cookie is kept.

### POST /auth/logout (public, cookie)

Revokes the cookie's token family (if any) and clears the cookie. Always **204**.

## Users

### GET /users/me

Returns the user object shown above. A deleted or disabled account returns `401 TOKEN_INVALID`, even with an unexpired access token.

## Scene analysis

Visual intelligence only: the response describes the scene. It contains no camera settings, which come from the recommendation engine (Phase 5), never from the vision model ([ADR-0005](adr/0005-exposure-not-inferred-from-phone-imagery.md)). The image is analysed and discarded; it is never stored.

### POST /scene-analyses

Content type: `multipart/form-data`. Synchronous: the response arrives when the model has answered, typically within seconds. Each OpenAI attempt has its own read timeout (`OPENAI_TIMEOUT`, 60 s). A timed-out attempt is not retried, but a 429 or 5xx can be, so the worst case is about (`OPENAI_MAX_RETRIES` + 1) × `OPENAI_TIMEOUT` plus short pauses.

| Field | Rules |
|---|---|
| `image` | Required. JPEG only, detected from the bytes (the declared type is ignored). At most 2 MB, at most 2048 px on the long edge, at least 256 px on the short edge, and fully decodable. |
| `additionalContext` | Optional description of the scene, at most 500 characters. Treated as untrusted context by the model. |

Limited to 30 analyses per user per hour (`ANALYSIS_RATE_LIMIT_PER_USER_PER_HOUR`).

Response `201 Created`, with `Location: /api/v1/scene-analyses/{id}`:

```json
{
  "id": "6760a1f2c3b4d5e6f7a8b9c0",
  "createdAt": "2026-12-16T10:00:00Z",
  "schemaVersion": "scene-facts.v1",
  "additionalContext": "Kids playing football",
  "image": { "width": 1536, "height": 1152 },
  "facts": {
    "imageQuality": { "usable": true, "issues": [] },
    "sceneCategory": "LANDSCAPE",
    "sceneCategoryConfidence": "HIGH",
    "environment": "OUTDOOR",
    "primarySubject": { "description": "Snow-capped mountain range", "kind": "LANDSCAPE_FEATURE", "approximateDistance": "VERY_FAR", "confidence": "HIGH" },
    "secondarySubjects": ["Lake"],
    "lighting": { "source": "DIRECT_SUN", "quality": "HARD", "direction": "SIDE", "apparentBrightness": "BRIGHT", "contrast": "HIGH", "confidence": "MEDIUM" },
    "movement": { "primarySubject": "STATIONARY", "description": "Ripples on the lake", "confidence": "HIGH" },
    "challenges": ["HIGH_DYNAMIC_RANGE"],
    "compositionSuggestions": ["Place the horizon on the lower third to give the peaks room"],
    "observations": ["Bright sky above shaded foreground trees"],
    "assumptions": ["The sun is to the left of the frame"],
    "uncertainties": ["Actual scene brightness can't be measured from a phone frame"]
  }
}
```

`facts` follows the `scene-facts.v1` schema; enums and limits are listed in [AI-PROMPTS](AI-PROMPTS.md#scene-facts-schema). Confidence is categorical (`LOW`, `MEDIUM`, `HIGH`), never a number. `apparentBrightness` describes how the phone's auto-exposed frame looks, not a measurement.

| Status | Code | When |
|---|---|---|
| 400 | `VALIDATION_FAILED` | Missing image, wrong dimensions, undecodable image, or `additionalContext` too long |
| 413 | `PAYLOAD_TOO_LARGE` | Image over 2 MB |
| 415 | `UNSUPPORTED_MEDIA_TYPE` | Not a JPEG, or the request isn't multipart |
| 422 | `ANALYSIS_REFUSED` | The model declined to describe the frame. Try a different view. |
| 429 | `RATE_LIMITED` | Hourly allowance used; see `Retry-After` |
| 502 | `ANALYSIS_FAILED` | The model's answer was incomplete or not valid scene facts. Retrying may help. |
| 503 | `ANALYSIS_UNAVAILABLE` | Analysis isn't configured on this server, or OpenAI is unreachable or overloaded (`Retry-After: 30`) |
| 504 | `ANALYSIS_TIMEOUT` | OpenAI didn't answer within the timeout |

### GET /scene-analyses/{id}

Returns one analysis in the same shape. Only its owner can read it: anyone else gets `404 RESOURCE_NOT_FOUND`, the same as for an id that doesn't exist.

Listing and deleting analyses arrive with history (Phase 7).

## Health (public)

| Endpoint | 200 | 503 |
|---|---|---|
| `GET /actuator/health/liveness` | Process alive | — |
| `GET /actuator/health/readiness` | Ready | MongoDB unreachable |
| `GET /actuator/health` | Aggregate status; details only for `ADMIN` | Any group down |
| `GET /actuator/info` | Build information | — |

## Access tokens

| Property | Value |
|---|---|
| Algorithm | ES256 (P-256) |
| Header | `kid` = first 8 bytes (hex) of the SHA-256 of the public key |
| Claims | `iss`, `sub` (user id), `iat`, `exp`, `jti`, `roles` (e.g. `["USER"]`) |
| Lifetime | 15 minutes |
| Clock skew allowed | 30 seconds |

Clients must treat the token as opaque.

## Errors

Every error is an [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) problem detail, with content type `application/problem+json`:

```json
{
  "type": "https://scenesense.app/problems/validation-failed",
  "title": "Validation failed",
  "status": 400,
  "detail": "The request contains invalid fields.",
  "instance": "/api/v1/auth/register",
  "code": "VALIDATION_FAILED",
  "timestamp": "2026-12-10T10:00:00Z",
  "details": [{ "field": "email", "message": "Enter a valid email address." }],
  "traceId": "b0fd5812-e9c5-4003-b00f-0308c726169b"
}
```

- **Branching:** clients branch on `code`, never on `title` or `detail`.
- **`details`:** always present; empty unless the code is `VALIDATION_FAILED`.
- **`traceId`:** matches the `X-Request-Id` response header and the server logs.

### Error codes

| Code | Status | Meaning |
|---|---|---|
| `VALIDATION_FAILED` | 400 | One or more fields are invalid; see `details` |
| `MALFORMED_REQUEST` | 400 | Body is not valid JSON, or a parameter has the wrong type |
| `AUTHENTICATION_REQUIRED` | 401 | No access token |
| `INVALID_CREDENTIALS` | 401 | Login failed |
| `TOKEN_EXPIRED` | 401 | Access token expired: refresh and retry |
| `TOKEN_INVALID` | 401 | Token malformed, wrongly signed, from another issuer, or for an unavailable account; or the refresh token is invalid |
| `ACCESS_DENIED` | 403 | Authenticated but not permitted |
| `REGISTRATION_DISABLED` | 403 | Self-registration is closed |
| `RESOURCE_NOT_FOUND` | 404 | No such resource or route |
| `METHOD_NOT_ALLOWED` | 405 | Wrong HTTP method |
| `CONFLICT` | 409 | Conflicting state (reserved) |
| `PAYLOAD_TOO_LARGE` | 413 | Body over the limit |
| `UNSUPPORTED_MEDIA_TYPE` | 415 | Wrong `Content-Type` |
| `ANALYSIS_REFUSED` | 422 | The model declined to analyse the image |
| `RATE_LIMITED` | 429 | Too many attempts; see `Retry-After` |
| `ANALYSIS_FAILED` | 502 | The AI provider answered, but not with valid scene facts |
| `ANALYSIS_UNAVAILABLE` | 503 | Scene analysis not configured, or the AI provider is unreachable or overloaded |
| `ANALYSIS_TIMEOUT` | 504 | The AI provider did not answer in time |
| `SERVICE_UNAVAILABLE` | 503 | A dependency (MongoDB) is unavailable |
| `INTERNAL_ERROR` | 500 | Unexpected failure; quote `traceId` when reporting |

The frontend additionally uses two client-side codes: `NETWORK_ERROR` (API unreachable) and `UNEXPECTED_RESPONSE` (a body that fails schema validation).
