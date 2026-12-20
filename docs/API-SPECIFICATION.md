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
| `thumbnail` | Optional small JPEG of the frame, kept in the user's history (PHASE-7-PLAN H4). Accepted only with `keepThumbnail=true`. At most 40 KB and 320 px on the long edge, checked like `image`. Checked before the model is called. |
| `keepThumbnail` | `true` only when the user chose to keep a thumbnail for this analysis. Default `false`; `true` without a `thumbnail` part is a 400. |

Limited to 30 analyses per user per hour (`ANALYSIS_RATE_LIMIT_PER_USER_PER_HOUR`).

Response `201 Created`, with `Location: /api/v1/scene-analyses/{id}`:

```json
{
  "id": "6760a1f2c3b4d5e6f7a8b9c0",
  "createdAt": "2026-12-16T10:00:00Z",
  "schemaVersion": "scene-facts.v1",
  "additionalContext": "Kids playing football",
  "image": { "width": 1536, "height": 1152 },
  "note": null,
  "hasThumbnail": false,
  "savedRecommendations": [],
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

- `note`: the user's note, or null.
- `hasThumbnail`: whether a thumbnail was kept with consent; fetch it from `/thumbnail`.
- `savedRecommendations`: the recommendations the user saved for this scene, newest first, without their snapshots: `{ "id", "createdAt", "intent", "equipmentLabel", "engineVersion", "favourite", "hasFeedback" }`.

## History

The caller's analyses and saved recommendations (Phase 7, [PHASE-7-PLAN](PHASE-7-PLAN.md)). Sign-in required; another user's analysis or saved recommendation is 404 for every method. Saving, notes, stars and feedback share a per-user allowance (`HISTORY_RATE_LIMIT_WRITES_PER_USER_PER_HOUR`, default 60; over it, 429 `RATE_LIMITED` with `Retry-After`). **Deletion is never limited.**

### GET /scene-analyses

History, newest first. Query: `limit` (1–50, default 20), `cursor` (from the previous page's `nextCursor`), `favourites=true` (only analyses with a starred saved recommendation).

```json
{
  "items": [
    { "id": "…", "createdAt": "2026-12-16T10:00:00Z", "sceneCategory": "LANDSCAPE", "primarySubject": "Snow-capped mountain range",
      "hasThumbnail": true, "noteExcerpt": "Golden hour on the ridge", "savedCount": 2, "favouriteCount": 1 }
  ],
  "nextCursor": "MTc2NTg…",
  "total": 23
}
```

`nextCursor` is null on the last page; `noteExcerpt` is the first 120 characters. A cursor that can't be read is 400 with `details[0].field` = `cursor`.

### PUT /scene-analyses/{id}/note

`{ "note": "…" }`, trimmed, at most 1,000 characters; blank or null clears it. Returns the analysis as `GET /scene-analyses/{id}`.

### GET /scene-analyses/{id}/thumbnail

The thumbnail JPEG (`Content-Type: image/jpeg`, `Cache-Control: no-cache, private`). 404 when none was kept. It needs the bearer token, so a browser fetches it and shows it from a blob URL.

### DELETE /scene-analyses/{id}/thumbnail

Removes the thumbnail. `204`.

### DELETE /scene-analyses/{id}

Deletes the analysis with its saved recommendations, note, feedback and thumbnail. Usage records for its cost stay, without the link to it. `204`.

### DELETE /scene-analyses?confirm=all

Deletes all of the caller's analyses and saved recommendations. Without `confirm=all`: 400. `204`.

### POST /saved-recommendations

Keeps a recommendation. The body is the same as `POST /recommendations`; the server runs the engine for it and stores the request and the response it produced, so a client can't store settings of its own. Errors are those of `POST /recommendations`, plus 409 `CONFLICT` at 50 saved recommendations for one analysis.

Response `201 Created`, with `Location: /api/v1/saved-recommendations/{id}`:

```json
{
  "id": "…", "sceneAnalysisId": "…", "createdAt": "…", "updatedAt": "…",
  "favourite": false, "intent": "BALANCED",
  "equipmentLabel": "Canon EOS R6 Mark II with Canon RF24-105mm F4-7.1 IS STM",
  "engineVersion": "photography-engine.v1",
  "currentEngineVersion": "photography-engine.v1",
  "request": { "sceneAnalysisId": "…", "intent": "BALANCED", "focalLengthMm": null, "meterReading": null, "equipment": { … } },
  "recommendation": { … as POST /recommendations returned it when saved … },
  "feedback": null
}
```

The snapshot is never recalculated: getting settings again uses today's engine through `POST /recommendations`. `currentEngineVersion` is the engine this server runs now; when it differs from `engineVersion`, settings may differ if the user gets them again.

### GET /saved-recommendations/{id}

One saved recommendation, as above.

### PUT /saved-recommendations/{id}/favourite

`{ "favourite": true }`. Returns the saved recommendation.

### PUT /saved-recommendations/{id}/feedback

`{ "outcomes": ["TOO_DARK", "TOO_MUCH_NOISE"], "comment": "Indoors" }`. `outcomes`: one or more of `WORKED`, `TOO_BRIGHT`, `TOO_DARK`, `SUBJECT_BLURRY`, `BACKGROUND_NOT_BLURRED_ENOUGH`, `SUBJECT_OUT_OF_FOCUS`, `TOO_MUCH_NOISE`; `WORKED` can't be combined with another. `comment`: optional, at most 500 characters. Replaces any earlier feedback. Feedback is stored for review and never changes recommendations. Returns the saved recommendation.

### DELETE /saved-recommendations/{id}

`204`.

## Recommendations

Camera settings from the photography engine ([PHASE-5-PLAN §6](PHASE-5-PLAN.md#6-step-2-api-and-screens)). Deterministic: no AI call, and nothing is stored. Every value has a status and evidence ([ADR-0005](adr/0005-exposure-not-inferred-from-phone-imagery.md)).

### POST /recommendations

```json
{
  "sceneAnalysisId": "6760a1f2c3b4d5e6f7a8b9c0",
  "intent": "BALANCED",
  "focalLengthMm": 35,
  "meterReading": { "aperture": 8, "shutterSeconds": 0.004, "iso": 100 },
  "equipment": { "genericProfileId": "aps-c-kit-zoom" }
}
```

| Field | Rules |
|---|---|
| `sceneAnalysisId` | Required. One of the caller's own analyses; the scene facts are loaded from it, never sent. |
| `intent` | Optional; default `BALANCED`. Only configured intents (see `GET /intents`); others get 400 on `intent`. |
| `focalLengthMm` | Optional, 1–2000, within the lens's range. Missing: the lens's long end is assumed (recorded in `assumptions`). |
| `meterReading` | Optional. What the user's camera meters at 0 compensation: `aperture` (f/0.8–45), `shutterSeconds` (1/16000–30), `iso` (25–409600): the engine's scales, so nothing is clipped. Each is rounded to the nearest third stop. With it, shutter speed becomes an exact value. |
| `equipment` | Required, exactly one of: `genericProfileId`; both `camera` and `lens` (below); `savedEquipmentId`, one of the caller's kits, with optional `lensIndex` (0–49, the kit lens's position; default 0); or `cameraId` and `lensId`, a catalogue body and a lens that fits it. Catalogue entries count only where the server offers them ([saved equipment](#saved-equipment)). |

User-entered `camera`: `sensorFormat` (`MEDIUM_FORMAT`, `FULL_FRAME`, `APS_H`, `APS_C`, `APS_C_CANON`, `FOUR_THIRDS`, `ONE_INCH`), optional `cropFactor` (0.6–6), `isoMinimum` (25–3200), `isoMaximum` (100–819200, at least the minimum), `slowestShutterSeconds` (1–3600), `fastestShutterSeconds` (1/64000–1/30), optional `stabilisation` (`presence`: `YES`, `NO` or `UNKNOWN`; `ratedStops` 0.5–10, only with `YES`), optional `name` (≤ 80), and optional flags `faceEyeDetection`, `animalDetection`, `tracking`, `spotMetering`, `bracketing`. Other capabilities come from the generic base.

User-entered `lens`: `focalLengthMinimumMm` and `focalLengthMaximumMm` (1–2000), `maximumApertureWide` and `maximumApertureTele` (f/0.7–32, tele not wider than wide), `minimumAperture` (f/2–64, narrower than both), optional `stabilisation` and `name`. Camera and lens limits beyond the engine's scales (f/0.8–45, 30 s–1/16000 s, ISO 25–409600) are treated as the end of the scale, which only narrows what is recommended.

Response `200 OK`:

```json
{
  "sceneAnalysisId": "6760a1f2c3b4d5e6f7a8b9c0",
  "engineVersion": "photography-engine.v1",
  "intent": "BALANCED",
  "intentVersion": 1,
  "heuristicsVersion": 1,
  "equipment": { "genericProfileId": "aps-c-kit-zoom", "savedEquipmentId": null, "lensIndex": null, "cameraId": null, "lensId": null, "cameraName": "Generic APS-C body", "cameraSource": "GENERIC", "lensName": "Generic 18–55 mm f/3.5–5.6 kit zoom", "lensSource": "GENERIC", "focalLengthMm": null },
  "settings": [
    { "setting": "APERTURE", "status": "FIXED", "evidence": ["SCENE_INFERENCE", "GENERIC_PROFILE"], "value": "…", "display": "f/8", "minimum": null, "maximum": null,
      "explanation": { "reason": "…", "expectedResult": "…", "tradeOffs": "…", "adjustment": "…" }, "manufacturerTerm": null },
    { "setting": "SHUTTER_SPEED", "status": "REQUIRES_METERING", "evidence": ["SCENE_INFERENCE", "GENERIC_PROFILE"], "value": null, "display": "…", "minimum": null, "maximum": null, "explanation": { "reason": "…" } }
  ],
  "shutterFloor": { "value": "…", "display": "1/80 s", "cause": "CAMERA_SHAKE", "handheldOnly": true, "tripodLimit": null, "explanation": "…" },
  "shutterTarget": null,
  "meteredExposure": null,
  "warnings": [],
  "assumptions": [{ "code": "GENERIC_EQUIPMENT", "message": "…" }],
  "equipmentAdvice": [],
  "alternatives": []
}
```

- `settings`: one entry each for `SHOOTING_MODE`, `APERTURE`, `SHUTTER_SPEED`, `ISO`, `FOCUS_MODE`, `FOCUS_AREA`, `METERING`, `WHITE_BALANCE`, `EXPOSURE_COMPENSATION`. `status`: `FIXED`, `RANGE` (`minimum` and `maximum` set), `REQUIRES_METERING` (`value` null and no number in `display`), `UNSUPPORTED_BY_EQUIPMENT`.
- `evidence`: `SCENE_INFERENCE`, `EQUIPMENT_SPEC` (verified manufacturer data only), `USER_METER_READING`, `USER_INPUT`, `GENERIC_PROFILE`, `UNVERIFIED_EQUIPMENT_SPEC` (a catalogue entry nobody has checked yet; only where unverified entries are switched on).
- `manufacturerTerm` (each setting): the camera maker's own name for the value, `{ "name": "Av", "sourceUrl": "…", "sourceTitle": "…", "verification": "UNVERIFIED" }`, or null. Only for `SHOOTING_MODE`, `FOCUS_MODE` and `METERING`, only for a catalogue camera (named directly or in a saved kit) whose entry states that mode and whose manufacturer's names have one; null for generic profiles and user-entered cameras. Unverified names appear only where unverified catalogue entries are shown. `display` keeps the neutral wording (PHASE-4-PLAN §15).
- `learnMore` (each setting): up to two guide sections about the setting, `[{ "guideSlug": "aperture", "guideTitle": "Aperture", "anchor": "lens-sharpness", "heading": "Sharpness across the frame", "status": "DRAFT" }]`, chosen from the guides' tags with no model involved (PHASE-6-PLAN K9; rules in [KNOWLEDGE-BASE-DESIGN](KNOWLEDGE-BASE-DESIGN.md#learn-more-and-related-reading)). Empty when no section is tagged. Saved recommendations keep the links as they were when saved; older saves have none, and clients default the field to empty.
- `equipment`: how the request named the equipment (`genericProfileId`, `savedEquipmentId` with `lensIndex`, or `cameraId` with `lensId`; the others null) and the names and sources used.
- `cameraSource`, `lensSource`: `MANUFACTURER_VERIFIED`, `MANUFACTURER_UNVERIFIED`, `USER_INPUT`, `GENERIC`. A saved kit can mix a catalogue body with a lens the user described.
- `shutterTarget`: only for a blur intent (`MOTION_BLUR`), otherwise null. `{ "value": "…", "display": "1/2 s", "kind": "FLOWING", "explanation": "…" }`, with `kind` one of `PANNING`, `FLOWING`, `NIGHT_LIGHTS`. A guideline for how slow to go for the effect, never the shutter speed itself: without a meter reading `SHUTTER_SPEED` is still `REQUIRES_METERING`.
- `meteredExposure`: the reading as rounded, with its EV₁₀₀; null without a reading.

| Status | Code | When |
|---|---|---|
| 400 | `VALIDATION_FAILED` | A field above is missing or out of range, the equipment names no source or more than one, the generic profile is unknown, a catalogue entry isn't offered or the lens doesn't fit the body (on `equipment.cameraId`, `equipment.lensId` or `equipment.lensIndex`), the kit has no lens at `lensIndex`, the focal length is outside the lens, or the intent isn't configured |
| 400 | `MALFORMED_REQUEST` | Not valid JSON, or an unknown enum value |
| 404 | `RESOURCE_NOT_FOUND` | No such analysis, or no such saved kit, for this user |

### GET /intents

The configured creative intents, default first: `[{ "id": "BALANCED", "name": "Balanced", "description": "…", "isDefault": true }, …]`. All nine are configured ([CREATIVE-INTENTS](CREATIVE-INTENTS.md)).

### GET /equipment/generic-profiles

The generic profiles (PHASE-5-PLAN S1): `id`, `name`, `description`, and the `camera` and `lens` values (conservative floors for the class, not any product's specification), so the web app can show them and pre-fill a user's own gear.

## Saved equipment

The caller's kits ([PHASE-4-PLAN §14](PHASE-4-PLAN.md#14-step-3-plan-saved-equipment-approved-2026-12-18)). Sign-in required. Another user's kit is 404 for every method. Saving, changing and deleting share a per-user allowance (`EQUIPMENT_RATE_LIMIT_WRITES_PER_USER_PER_HOUR`, default 60); over it: 429 `RATE_LIMITED` with `Retry-After`.

### GET /equipment

The caller's kits, oldest first.

### POST /equipment

```json
{
  "nickname": "Travel kit",
  "camera": { "catalogueId": "canon-eos-r6-mark-ii" },
  "lenses": [
    { "catalogueId": "canon-rf24-105mm-f4-7-1-is-stm" },
    { "userEntered": { "name": "Old 50", "focalLengthMinimumMm": 50, "focalLengthMaximumMm": 50,
                       "maximumApertureWide": 1.8, "maximumApertureTele": 1.8, "minimumAperture": 22 } }
  ],
  "isDefault": true
}
```

| Field | Rules |
|---|---|
| `nickname` | Required, ≤ 40 characters, unique per user ignoring case (409 `CONFLICT` otherwise) |
| `camera` | Required: `catalogueId` (a body the server offers) or `userEntered` (as `camera` in `POST /recommendations`), not both |
| `lenses` | 1–10 (`scenesense.equipment.max-lenses-per-kit`). Each `catalogueId` or `userEntered` (as `lens` in `POST /recommendations`). A catalogue lens must fit a catalogue body (mount, and a coverage the body takes or crops for); a camera the user describes takes only described lenses; a camera with a built-in lens takes only that lens; a catalogue lens appears once. Errors name the part: `camera`, `lenses[i]`. |
| `isDefault` | Optional. The first kit is always the default; `true` moves the default to this kit. |

At most 10 kits per user (`scenesense.equipment.max-kits-per-user`); the 11th gets 409 `CONFLICT`.

Response `201 Created`, with `Location: /api/v1/equipment/{id}`:

```json
{
  "id": "…", "nickname": "Travel kit", "isDefault": true,
  "camera": { "catalogueId": "canon-eos-r6-mark-ii", "userEntered": null, "name": "Canon EOS R6 Mark II", "source": "MANUFACTURER_VERIFIED", "available": true },
  "lenses": [
    { "index": 0, "catalogueId": "canon-rf24-105mm-f4-7-1-is-stm", "userEntered": null, "name": "Canon RF24-105mm F4-7.1 IS STM", "source": "MANUFACTURER_VERIFIED", "available": true, "cropMode": false, "focalLengthMinimumMm": 24.0, "focalLengthMaximumMm": 105.0 },
    { "index": 1, "catalogueId": null, "userEntered": { "…": "…" }, "name": "Old 50", "source": "USER_INPUT", "available": true, "cropMode": false }
  ],
  "catalogueVersionAtSave": 1, "createdAt": "…", "updatedAt": "…"
}
```

- `source`: `MANUFACTURER_VERIFIED`, `MANUFACTURER_UNVERIFIED` or `USER_INPUT`; null, with `name` null and `available` false, when the catalogue entry isn't offered here (an unverified entry saved where those were shown).
- `available`: the part can be used for recommendations. A lens is available only when its camera is too.
- `focalLengthMinimumMm`, `focalLengthMaximumMm` (lenses): the lens's focal range, so a client can ask for a focal length; null when the entry isn't available.
- `index`: what `POST /recommendations` takes as `lensIndex`. It follows the order of `lenses` and changes when the kit is replaced.

### GET /equipment/{id}

One kit, as above.

### PUT /equipment/{id}

Replaces the kit; the body as for `POST`. `isDefault` null keeps the kit's current state. `createdAt` is kept.

### DELETE /equipment/{id}

`204 No Content`. Permanent. Deleting the default leaves no default.

### PUT /equipment/{id}/default

Makes the kit the default (no body); any other default is cleared. Returns the kit.

## Camera and lens catalogue

Read-only ([PHASE-4-PLAN §6.2](PHASE-4-PLAN.md#62-api)). Sign-in required. Only verified entries are offered unless `CATALOGUE_SHOW_UNVERIFIED` is on, for local review only; the `prod` profile refuses it. Until entries are verified (Phase 4 step 2), production offers none.

### GET /manufacturers

`[{ "id": "CANON", "name": "Canon" }, …]`: Canon, Sony, Nikon, Fujifilm, Panasonic, OM System, Ricoh.

### GET /cameras

Query, all optional: `manufacturer` (an id above), `type` (`DSLR`, `MIRRORLESS`, `COMPACT`, `BRIDGE`), `q` (≤ 80 characters; every word must appear in the manufacturer and model). Sorted by manufacturer, then model.

```json
[{ "id": "…", "manufacturer": "CANON", "manufacturerName": "Canon", "model": "…", "type": "MIRRORLESS",
   "sensorFormat": "FULL_FRAME", "lensMount": "…", "builtInLensId": null,
   "verification": { "status": "VERIFIED", "verifiedOn": "2026-12-19", "retired": false } }]
```

### GET /cameras/{id}

One body. Every value is as the manufacturer states it, or `null` when not stated. Each group names the `source` it came from: `sensor`, `mount` (`lensMount` or `builtInLensId`; `autoCrop` lists the lens coverages the body crops for, with the crop factor), `iso` (native and extended), `shutter` (mechanical and electronic), `exposureModes`, `autofocus`, `metering`, `stabilisation`, `imageFormats`. `sources` lists `{ key, url, title, documentVersion, region, retrievedOn }`. Retired bodies still resolve, marked `retired`. 404 `RESOURCE_NOT_FOUND` for an unknown id, or for an unverified one while those are off.

### GET /lenses

Query, optional: `cameraId`, which returns only lenses the body takes natively (no adapters), with `cropMode` true where the body crops the frame for the lens; `q`, as for cameras. Built-in lenses are listed only with their camera. An unknown `cameraId` gets 400 on `cameraId`. Each item has `id`, `manufacturer`, `manufacturerName`, `model`, `lensMount` (`FIXED` for a built-in lens), `coverage`, the focal length range, the maximum aperture at each end, `cropMode` (null without `cameraId`) and `verification`.

### GET /lenses/{id}

One lens: the summary fields plus `optics` (focal lengths, maximum apertures and `source`), `minimumAperture` (`wide`, `tele` and `source`), `stabilisation` (or null), `sources` and `verification`.

## Knowledge (Phase 6)

Sign-in required. Guides are served as written; nothing here produces or changes a camera setting ([KNOWLEDGE-BASE-DESIGN](KNOWLEDGE-BASE-DESIGN.md)). Guides with `status: DRAFT` have not been reviewed by the owner and are offered, labelled, unless `KNOWLEDGE_SHOW_DRAFTS=false` (then they are 404 and absent from topics and search).

### GET /knowledge/topics

The Learning Centre topics in display order, each with its guides: `[{ id, title, summary, guides: [{ slug, title, summary, status, version }] }]`. A topic may have no guides yet.

### GET /knowledge/guides/{slug}

`{ slug, title, topic, summary, status, version, sections: [{ heading, anchor, blocks, tags }], sources: [{ id, title, publisher, url, type }] }`. A block is `{ type: "PARAGRAPH", text }` or `{ type: "LIST", items: [...] }`, plain text only. `tags` holds `settings`, `intents`, `scenes` and `challenges` (enum names). 404 `RESOURCE_NOT_FOUND` for an unknown or hidden guide.

### GET /knowledge/search?q=…&topic=…

Up to 10 passages: `{ query, mode, items: [{ guideSlug, guideTitle, heading, anchor, excerpt, status, source, matchedBy }] }`.

- `mode`: `SEMANTIC_AND_KEYWORD`, or `KEYWORD_ONLY` when embeddings aren't configured or the query couldn't be embedded in time.
- `matchedBy`: `SEMANTIC`, `KEYWORD` or both.
- `excerpt`: up to about 300 characters of the passage.
- 400 `VALIDATION_FAILED` (`details[].field` `q` or `topic`) for a query under 2 or over 200 characters, or an unknown topic.
- 429 `RATE_LIMITED` with `Retry-After` past `KNOWLEDGE_SEARCH_PER_USER_PER_HOUR` (default 120).

### GET /knowledge/related?sceneAnalysisId=…&intent=…

Up to three guide sections for one of the user's scene analyses and a creative intent (default `BALANCED`): `{ sceneAnalysisId, intent, mode, items }`, with items as in search, at most one per guide. The query is built from the scene's category and challenges and the intent, never from the user's own text. Another user's or an unknown analysis is 404; an unknown intent or a missing `sceneAnalysisId` is 400. Rate-limited with the search allowance, counted separately.

### POST /knowledge/ask

Ask SceneSense (PHASE-6-PLAN K8): an answer written by the model **only from guide passages**, each paragraph citing its sections. Body: `{ "question": "…" }`, 3–300 characters after whitespace is tidied. It's a POST so the question stays out of URLs and access logs; the web app puts it in an address only if the user chooses "Search the guides instead". The question is never stored, logged or cached; the account must be active.

```json
{
  "question": "How do I blur the background?",
  "status": "ANSWERED",
  "mode": "SEMANTIC_AND_KEYWORD",
  "paragraphs": [{ "text": "Open the aperture to a small f-number…", "citations": [1] }],
  "citations": [{ "number": 1, "guideSlug": "aperture", "guideTitle": "Aperture", "heading": "Blurring the background", "anchor": "background-blur", "status": "DRAFT", "source": { "id": "scenesense-guides", "…": "…" } }],
  "basedOnDrafts": true
}
```

- `status` `NOT_COVERED` (with no paragraphs or citations) when retrieval finds no passage (then no model call is made), when the model says the passages don't answer it, or when no paragraph cites a passage it was given.
- `basedOnDrafts` is true when any cited section is not yet reviewed.
- Limited to 20 questions per user per hour (`KNOWLEDGE_ASK_PER_USER_PER_HOUR`), separate from search.

| Status | Code | When |
|---|---|---|
| 400 | `VALIDATION_FAILED` | Question too short or too long (`question` field) |
| 422 | `ANSWER_REFUSED` | The model declined to answer |
| 502 | `ANSWER_FAILED` | The model's reply was incomplete or not a valid answer |
| 503 | `ANSWER_UNAVAILABLE` | No OpenAI key on this server, or OpenAI unreachable or overloaded (`Retry-After: 30`) |
| 504 | `ANSWER_TIMEOUT` | No answer within the timeout |

### GET /knowledge/sources/{id}

`{ id, title, publisher, type, url, version, published, licence, ingested, manufacturer, cameraModels }`. `ingested` says whether the source's text is stored and searched; `LINK_ONLY` sources are cited and linked only. 404 for an unknown id.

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
| `ANSWER_REFUSED` | 422 | The model declined to answer a question about the guides |
| `ANSWER_FAILED` | 502 | The AI provider answered, but not with a valid answer |
| `ANSWER_UNAVAILABLE` | 503 | Ask SceneSense not configured, or the AI provider is unreachable or overloaded |
| `ANSWER_TIMEOUT` | 504 | The AI provider did not answer a question in time |
| `SERVICE_UNAVAILABLE` | 503 | A dependency (MongoDB) is unavailable |
| `INTERNAL_ERROR` | 500 | Unexpected failure; quote `traceId` when reporting |

The frontend additionally uses two client-side codes: `NETWORK_ERROR` (API unreachable) and `UNEXPECTED_RESPONSE` (a body that fails schema validation).
