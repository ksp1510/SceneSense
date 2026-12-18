# SceneSense: Phase 4 plan (camera equipment)

**Status:** approved by the owner on 2026-12-18, including D4–D10 and the §7 model list. Step 1 (catalogue foundation) implemented on 2026-12-18; the details that differ from this plan are in §12.
**Inputs:** [PROJECT-INSTRUCTIONS](PROJECT-INSTRUCTIONS.md) §5 and §6; [PRD](PRD.md) §D, FR-06; [TDD](TDD.md) §4.2, §4.3, §9, §10; [PHASE-5-PLAN](PHASE-5-PLAN.md) §6 (S1–S3, which deferred saved equipment and the verified catalogue to this phase); [ADR-0005](adr/0005-exposure-not-inferred-from-phone-imagery.md).

## 1. Goal and scope

Phase 5 recommends settings from a generic profile or gear the user types in. Phase 4 lets the user **pick their actual camera and lens from a verified catalogue** and **save their equipment to their account**, so recommendations use the manufacturer's real limits, shown with `EQUIPMENT_SPEC` evidence.

**In scope**

- A camera and lens catalogue as versioned data, every value traceable to a manufacturer source and carrying a verification status.
- A first set of entries: two or three current bodies per manufacturer, plus their kit lenses (§7).
- Mount and lens-coverage compatibility, including APS-C lenses on full-frame bodies and fixed-lens cameras.
- Catalogue entries mapped into the engine's `CameraSpec` and `LensSpec`, falling back to the generic floor for any value the manufacturer doesn't state.
- Saved equipment (`user_equipment`): create, list, update, delete and set the default, with ownership checks; moving gear saved in the browser to the account.
- Recommendations from saved equipment or a catalogue pair, alongside the existing generic and user-entered options.
- Manufacturer names for modes (Av/A, Evaluative/Matrix), deferred from Phase 5.
- Screens: equipment onboarding, Profile → My equipment, and the equipment picker on the results screen.

**Not in Phase 4**

| Item | Where |
|---|---|
| Lens adapters (EF→RF, F→Z) and teleconverters | Later; see D7 |
| Full manufacturer ranges | Grows after Phase 4, entry by entry, through the same review |
| Manual text in explanations (citations) | Phase 6, knowledge base |
| A self-service tool for users to submit catalogue corrections | Later; corrections come through pull requests |

## 2. Decisions

| # | Decision | Choice | Reason |
|---|---|---|---|
| D1 | Source of specifications (roadmap decision 2) | **Owner's decision (2026-12-18):** manufacturer spec pages and manuals. Claude drafts each entry only from pages it has actually fetched, recording the URL; entries stay `UNVERIFIED` until the owner checks them against the source. | PROJECT-INSTRUCTIONS §5: never invent specifications; prioritise official documentation. Specifications are facts: we store values and URLs, never copied text, so no licence is needed. |
| D2 | First models | **Owner's decision:** two or three current bodies per manufacturer plus their kit lenses, about 20 bodies and 30 lenses. Proposed list in §7. | Covers all seven manufacturers and every camera type early; grows later. |
| D3 | Where equipment lives | **Owner's decision:** the catalogue as versioned JSON in the repo (`photography/catalogue/`), loaded and validated at startup like the intents and generic profiles. Saved equipment in MongoDB (`user_equipment`). | Every specification change is reviewed in a pull request. The catalogue is small (hundreds of entries), read-only and identical for everyone, so it's served from memory. This replaces the `camera_models` and `lenses` collections sketched in TDD §9 (an ADR records the change). |
| D4 | Unverified entries | Offered only where `CATALOGUE_SHOW_UNVERIFIED=true`: local development, so the owner can review them in the app. Vercel previews use the production API, so they show only `VERIFIED` entries. In production, only `VERIFIED` entries are offered, and the `prod` profile refuses the flag. | An unchecked value must never reach users as a manufacturer specification. |
| D5 | Provenance | Each entry lists its sources (URL, title, document version or firmware, date retrieved), and **each field group cites one source**: ISO, shutter, autofocus, metering, stabilisation, formats, lens optics. | Specifications often come from more than one page (spec page and manual). A reviewer can check each value against the exact page. |
| D6 | Values the manufacturer doesn't state | Left `null`, never guessed. The engine fills them from the generic floor for that sensor format, gives those values `GENERIC_PROFILE` evidence, and adds a notice naming them. | §5. Needs a small engine change: a source per limit rather than one per camera (§4.3). |
| D7 | Adapters | Out of scope: a lens is offered only for bodies whose mount accepts it natively. | Adapter behaviour (autofocus, stabilisation, aperture control) varies and is rarely in a single manufacturer document. |
| D8 | Shutter limits | Record mechanical and electronic shutter ranges separately. The engine uses the **mechanical** range (on a body with no mechanical shutter, the electronic range); when the electronic shutter goes faster and the plan needs it, a notice says so, with its trade-off (rolling-shutter distortion, banding under artificial light). | Mechanical is the safe default every photographer can use. |
| D9 | ISO | Native range only (as the engine assumes today). Extended ISO is recorded but never recommended. | Matches `CameraSpec`'s existing contract. |
| D10 | Saved equipment limits | Up to 10 saved kits per user, each one body with up to 10 lenses; one is the default. | Bounds a document's size; well above normal use. |

## 3. Catalogue data

### 3.1 Files

```
backend/src/main/resources/photography/catalogue/
  manufacturers.v1.json     the seven manufacturers, with their mode names (§5)
  mounts.v1.json            mounts and which lens coverages each accepts
  cameras/canon.v1.json     one file per manufacturer
  lenses/canon.v1.json
  …
```

### 3.2 Camera entry

```json
{
  "id": "canon-example-body",
  "manufacturer": "CANON",
  "model": "…",
  "type": "MIRRORLESS",
  "sensorFormat": "…",
  "cropFactor": null,
  "lensMount": "CANON_RF",
  "builtInLensId": null,
  "iso": { "nativeMinimum": 0, "nativeMaximum": 0, "extendedMaximum": null, "source": "spec" },
  "shutter": { "mechanicalSlowestSeconds": 0, "mechanicalFastestSeconds": 0, "electronicSlowestSeconds": null, "electronicFastestSeconds": null, "bulb": true, "source": "spec" },
  "exposureModes": { "values": ["…"], "source": "manual" },
  "autofocus": { "focusModes": ["…"], "focusAreas": ["…"], "subjectDetection": ["…"], "source": "spec" },
  "metering": { "values": ["…"], "source": "spec" },
  "stabilisation": { "presence": "…", "ratedStops": null, "source": "spec" },
  "imageFormats": { "values": ["…"], "bracketing": null, "source": "spec" },
  "sources": {
    "spec": { "url": "https://…", "title": "… specifications", "documentVersion": null, "retrievedOn": "2026-12-19" },
    "manual": { "url": "https://…", "title": "… user guide", "documentVersion": "…", "retrievedOn": "2026-12-19" }
  },
  "verification": { "status": "UNVERIFIED", "verifiedBy": null, "verifiedOn": null, "notes": null }
}
```

*The values above are placeholders that show the shape only; real values come from a fetched source.*

- `type`: `DSLR`, `MIRRORLESS`, `COMPACT`, `BRIDGE`. Compacts and bridge cameras have a `builtInLensId` and no `lensMount`.
- `verification.status`: `UNVERIFIED` (drafted from a fetched source), `VERIFIED` (the owner checked every field against its cited source), `RETIRED` (kept so saved equipment still resolves, but no longer offered).
- Any field the manufacturer doesn't state is `null` (D6).

### 3.3 Lens entry

`id`, `manufacturer`, `model`, `lensMount` (`FIXED` for a built-in lens), `coverage` (`FULL_FRAME`, `APS_C`, `FOUR_THIRDS`, …: the image circle), `optics` (focal length range, maximum aperture at each end), `minimumAperture` (at each end, with its own source: on many zooms it changes with focal length, and sources often state it apart from the other optics; the engine uses the narrowest aperture available at every focal length), `stabilisation` (presence, rated stops), `sources`, `verification`, as for cameras.

### 3.4 Validation at startup

The application refuses to start if any entry:
- is missing a required field, has an unknown field, or has an out-of-range value (the same strict loading as the intents);
- cites a source that isn't listed, or lists a source without an `https` URL and a date retrieved;
- uses an unknown mount, refers to a lens that doesn't exist, or has a duplicate id;
- is `VERIFIED` without `verifiedBy` and `verifiedOn`.

## 4. Compatibility and the engine

### 4.1 Mounts

`mounts.v1.json` lists each mount and the lens coverages it accepts. For example, Canon RF accepts RF and RF-S lenses; Sony E accepts full-frame and APS-C E-mount lenses; Nikon Z accepts full-frame and DX lenses. The mount table also needs a source per mount. `GET /lenses?cameraId=` returns only lenses the body accepts natively (D7).

### 4.2 Crop lenses on full-frame bodies

An APS-C lens on a full-frame body makes the camera crop the frame. The engine then uses the APS-C format, crop factor and focal-length maths, and adds a notice. If the manufacturer's documentation doesn't confirm the body crops automatically, the pair isn't offered.

### 4.3 Mapping into the engine

- A `VERIFIED` entry maps to `SpecSource.MANUFACTURER_VERIFIED`, which step 2's S2 rule already turns into `EQUIPMENT_SPEC` evidence. An `UNVERIFIED` entry (development and previews only) maps to a new `SpecSource.MANUFACTURER_UNVERIFIED`, shown as "unverified", never `EQUIPMENT_SPEC`.
- `CameraSpec` and `LensSpec` gain a per-limit source (a small set of limits that came from the generic floor). The evidence logic uses it, so a value limited by a filled-in field shows `GENERIC_PROFILE` (D6). This is the only change to the engine. The full test suite, including the over 50,000-run sweep in `EngineEdgeCasesTest`, must pass unchanged.
- Subject detection maps to the engine's focus areas: face/eye → `FACE_EYE`, animal or bird → `ANIMAL`, plus tracking.

## 5. Manufacturer names

`manufacturers.v1.json` gives each manufacturer's names for the engine's neutral terms, each with its source. For example, aperture priority is "Av" on Canon and "A" on Nikon, Sony and Fujifilm; evaluative metering is "Evaluative" on Canon, "Matrix" on Nikon and "Multi" on Sony. These names are facts that also need sources, so they are entered and verified like the specifications. The recommendation shows the manufacturer's name with the neutral term ("Aperture priority (Av)"). Generic and user-entered equipment keeps the neutral names.

## 6. Saved equipment

### 6.1 `user_equipment` collection

```json
{
  "_id": "ObjectId",
  "userId": "ObjectId",
  "nickname": "Travel kit",
  "camera": { "catalogueId": "canon-example-body" },
  "lenses": [ { "catalogueId": "canon-example-lens" }, { "userEntered": { "…": "…" } } ],
  "isDefault": true,
  "catalogueVersionAtSave": 1,
  "createdAt": "ISODate",
  "updatedAt": "ISODate"
}
```

Each body and lens is either a catalogue reference or user-entered values (the same validation as `POST /recommendations` today). There's an index on `userId`, and at most one default per user, enforced in the service. A `RETIRED` catalogue entry still resolves, with a notice.

### 6.2 API

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/manufacturers` | The seven manufacturers |
| GET | `/cameras?manufacturer=&type=&q=` | Search the catalogue's bodies |
| GET | `/cameras/{id}` | One body with its sources and verification |
| GET | `/lenses?cameraId=&q=` | Lenses, optionally only those a body accepts |
| GET | `/lenses/{id}` | One lens |
| GET, POST | `/equipment` | The caller's saved kits; add one |
| GET, PUT, DELETE | `/equipment/{id}` | One kit: read, replace or delete. 404 for anyone but its owner |
| PUT | `/equipment/{id}/default` | Make it the default |

`POST /recommendations` gains two more equipment options: `{ "savedEquipmentId", "lensId" }` and `{ "cameraId", "lensId" }` (catalogue ids). The existing generic and user-entered options keep working.

### 6.3 Gear saved in the browser

After sign-in, if this browser holds gear from Phase 5 and the account has none, the app offers to save it to the account. Once it's saved, the browser copy is removed. If the user declines, the browser copy keeps working as before.

## 7. First catalogue entries (proposed list)

Model *names* only; no specification is entered until it has been fetched from the manufacturer. **The owner should confirm the list**: availability changes, and the owner's own gear could replace any entry.

| Manufacturer | Bodies | Lenses (kit and one common prime or zoom each) |
|---|---|---|
| Canon | EOS R50, EOS R6 Mark II, EOS 90D (DSLR) | the kit lenses of each |
| Sony | ZV-E10 II, α6700, α7 IV; RX10 IV (bridge) | kit lenses |
| Nikon | Z50 II, Z6III, D7500 (DSLR) | kit lenses |
| Fujifilm | X-S20, X-T5; X100VI (compact) | kit lenses; built-in lens |
| Panasonic | LUMIX G9II, LUMIX S5II; FZ1000 II (bridge) | kit lenses |
| OM System | OM-5 Mark II (replaced the OM-5, 2026-12-18), OM-1 Mark II | kit lenses |
| Ricoh | GR III, GR IIIx (compacts); PENTAX K-3 Mark III (DSLR) | built-in lenses; DSLR kit lens |

**How each entry is made:**
1. Claude fetches the manufacturer's spec page and manual, records the URLs, and drafts the entry `UNVERIFIED`.
2. If a site refuses automated fetches, the entry waits until the owner supplies the page or a PDF. Values are never filled from memory.
3. The owner checks each field group against its cited page, using a checklist generated from the entry, and marks it `VERIFIED`.

## 8. Steps

| Step | Delivers | Depends on |
|---|---|---|
| 1. Catalogue foundation | Records, loader and validation (§3.4); mounts; mapping into the engine with per-limit sources (§4.3); catalogue read API; ADR-0009 (catalogue in repo files); `UNVERIFIED` visibility flag (D4). Tested with fixture entries marked as mock. | — |
| 2. First entries | The §7 list drafted from fetched sources; a review checklist; entries marked `VERIFIED` as the owner checks them. | Step 1's schema |
| 3. Saved equipment | `user_equipment`, the `/equipment` API, recommendations by saved or catalogue id; screens: onboarding (manufacturer → body → lenses), Profile → My equipment, picker on the results screen; moving browser gear to the account. | Step 1 (can start alongside step 2) |
| 4. Manufacturer names | `manufacturers.v1.json` mode names with sources, shown in recommendations. | Step 1 |

Step 2 runs alongside steps 3 and 4. Phase 4 is done when all four are implemented and at least one body and lens per manufacturer is `VERIFIED`.

## 9. Tests

- **Unit:** the catalogue loader (every rule in §3.4, plus the real catalogue files loading); mount and coverage compatibility; crop mode; mapping to `CameraSpec` and `LensSpec`, with generic fill-in and its evidence; only `VERIFIED` entries mapping to `EQUIPMENT_SPEC`; manufacturer names. `EngineEdgeCasesTest` extended to sweep every catalogue entry.
- **Integration:** the catalogue API, including the `UNVERIFIED` flag on and off; `/equipment` create, read, update, delete and default, with another user's kit returning 404, limits, and validation; recommendations by saved and catalogue id.
- **Frontend:** the onboarding flow, My equipment, the picker, the browser-to-account move, and the verification badge with its source link. Playwright: onboarding through to a recommendation with a catalogue body.

## 10. Documents to update

ADR-0009 (new); TDD §9 and §10 (the catalogue in files; the `MAXIMUM_DETAIL` and `cameraProfileId` leftovers in the sketch); DATABASE-SCHEMA (`user_equipment`); API-SPECIFICATION; ARCHITECTURE; TESTING-STRATEGY; ADR-0005 (the new `MANUFACTURER_UNVERIFIED` source); roadmap (decision 2 decided); CHANGELOG; README.

## 11. Risks

| Risk | Mitigation |
|---|---|
| Manufacturer sites refuse automated fetches | The owner supplies the page or PDF; the entry waits rather than being filled from memory |
| Regional pages or firmware updates differ | Record the page's region and document or firmware version; corrections through pull requests |
| Verification is the bottleneck | One checklist per entry, grouped by source page; Phase 4 needs only one verified body and lens per manufacturer to finish |
| A saved kit refers to a removed entry | Entries are retired, never deleted |

## 12. Step 1 as built

Step 1 delivered §3, §4 and the read API in §6.2, with an empty production catalogue (`index.v1.json`, `mounts.v1.json`) and an example catalogue for tests. These details differ from the plan above:

| Plan | As built | Why |
|---|---|---|
| `verification.status` `RETIRED` | `status` is `UNVERIFIED` or `VERIFIED`, with a separate `retired` flag | A retired entry still maps to the evidence its verification earns |
| `autofocus.subjectDetection` | `autofocus.focusAreas` uses the engine's focus areas directly (`FACE_EYE_DETECTION`, `ANIMAL_DETECTION`, `TRACKING`, …) | Avoids a second mapping between the data and the engine |
| A value limited by a filled-in field shows `GENERIC_PROFILE` (§4.3) | When an ISO or shutter limit is filled, every value limited by the equipment carries `GENERIC_PROFILE` alongside the camera's evidence. Filled capabilities (RAW, bracketing, focus, metering) don't limit the exposure values, so they appear only in the notice that names the filled values. | The engine doesn't track which limit bound each value. Marking all of them over-reports rather than under-reports, and restricting the marking to exposure limits keeps a verified body with one unstated capability from reading as generic. |
| Values not stated are filled (D6) | `sensor`, `mount` and `exposureModes` are required, and lens optics too; RAW not stated is taken as *no RAW* rather than the generic profile's *RAW* | Every manufacturer states these, and the generic floor's assumptions are for interchangeable-lens cameras. Never recommending RAW to a camera that may lack it is the safe side. |
| Electronic shutter notice (D8) | `ELECTRONIC_SHUTTER_AVAILABLE`, when the subject needs a faster speed than the mechanical shutter or the scene is too bright for it, and a meter reading has been entered | The engine only knows those limits are hit once it has solved the exposure |
| Manufacturer file names `cameras/canon.v1.json` | Listed in `index.v1.json`, so a manufacturer's files are added with its first entries in step 2 | No empty files |
| Recommendations by catalogue id | Still step 3, with saved equipment | As planned. Step 1 tests the mapping directly. |

The frontend's response schemas accept the new evidence and source values. No screen uses the catalogue yet (step 3).

## 13. Step 2 progress

**Fetching manufacturer pages.** Canon's UK and Europe sites refuse both automated fetches and the browser extension (HTTP 403, "Access Denied"). Canon USA's pages load in the user's Chrome through the Claude extension, and its spec-sheet PDFs download directly. Pages are read in the browser; values are recorded with the manufacturer's public URL. Nothing is filled from memory: a value no source states stays null.

**Pilot (2026-12-18), all `UNVERIFIED`:**

| Entry | Sources | For the owner to check (in the entry's `verification.notes`) |
|---|---|---|
| Canon RF mount | EOS R50 spec sheet | Only RF-S (APS-C) coverage recorded so far; full-frame coverage is added with the first full-frame RF entry |
| Canon EOS R50 | EOS R50 spec-sheet PDF, linked from Canon USA's R50 page | The sheet says "APS-C CMOS sensor" but its "Screen Size" row reads 36.0 × 24.0 mm; the electronic first-curtain range is recorded as the mechanical range; manual focus not stated |
| Canon RF-S18-45mm F4.5-6.3 IS STM | Canon USA product page; Canon Camera Museum page | Maximum apertures come from the model name; minimum aperture f/18 at 18 mm (museum) against "f/32" (Canon USA) |

**Canon, rest of §7 (2026-12-18), all `UNVERIFIED`:** EOS R6 Mark II and EOS 90D from Canon USA's spec-sheet PDFs (text extracted locally); RF24-105mm F4-7.1 IS STM and EF-S18-135mm f/3.5-5.6 IS USM from Canon USA's PDF and the Canon Camera Museum; the EF mount; the RF mount now also accepts full-frame lenses. Points to check include: the R6 Mark II sheet lists no AF operation modes (focus modes are filled from the generic profile) and no crop factor for RF-S lenses (so RF-S lenses don't pair with it yet); the EF-S18-135mm's focal lengths and maximum apertures come only from its name.

**Sony (2026-12-18), all `UNVERIFIED`:** sony.com refuses automated fetches but its USA support spec pages and the helpguide.sony.net help guides read in the browser. Entries: the E mount; ZV-E10 II, α6700, α7 IV, RX10 IV (with its built-in lens); the E PZ 16-50mm F3.5-5.6 OSS II and FE 28-70mm F3.5-5.6 OSS. Points to check include: the ZV-E10 II has only an electronic shutter; the RX10 IV's mechanical fastest speed depends on aperture (1/1000 recorded, the speed available at every aperture); Sony's minimum-aperture ranges ("22-36") are read wide end first; and Sony's menu names are mapped to the engine's (each mapping is in the entry's notes).

**Nikon (2026-12-18), all `UNVERIFIED`:** from Nikon's online manuals (onlinemanual.nikonimglib.com) and imaging.nikon.com lens pages. Entries: the Z and F mounts; Z50II, Z6III, D7500; NIKKOR Z DX 16-50mm f/3.5-6.3 VR, NIKKOR Z 24-70mm f/4 S, AF-S DX NIKKOR 18-140mm f/3.5-5.6G ED VR. Points to check include: Nikon's spec pages list no face, eye or subject detection in the AF-area row, so none is recorded; the Z50II and D7500 pages list no in-body VR, so their stabilisation is left empty rather than recorded as absent; Nikon USA's store lists a different minimum aperture for the Z DX 16-50mm.

**Fujifilm (2026-12-18), all `UNVERIFIED`:** from fujifilm-x.com (global) spec and overview pages. Entries: the X mount; X-S20, X-T5, X100VI (with its built-in 23mm F2); XF18-55mmF2.8-4 R LM OIS. Points to check include: the P/A-mode shutter range (30 s) is recorded, though S/M modes reach 15 minutes; the XF18-55mm's 4-stop stabilisation comes from its overview page, not its spec table.

**Panasonic (2026-12-18), all `UNVERIFIED`:** from Panasonic North America's spec sheets (help.na.panasonic.com) and, for the FZ1000 II's ISO, modes and focus (missing from the US sheet), Panasonic Japan's spec page. Entries: the Micro Four Thirds and L mounts; LUMIX G9II, S5II, FZ1000 II (with its built-in lens); LEICA DG 12-60mm F2.8-4.0 and LUMIX S 20-60mm F3.5-5.6. Points to check include: the S5II sheet mentions APS-C lenses but gives no crop factor, so no automatic crop is recorded; the S 20-60mm sheet doesn't state full-frame coverage.

**OM System (2026-12-18), all `UNVERIFIED`:** the OM-1 Mark II from OM SYSTEM's spec-sheet PDF (text extracted locally) and its online manual, and the M.Zuiko Digital ED 12-40mm F2.8 PRO II from OM SYSTEM's US product page. **The OM-5 was replaced by the OM-5 Mark II** at the owner's request (2026-12-18): the OM-5's pages redirect to a US shop that no longer lists it and its spec PDF was refused. The OM-5 Mark II is drafted from its online instruction manual; its stabilisation rating is not stated there, and no animal detection is described.

**Ricoh (2026-12-18), all `UNVERIFIED`:** from Ricoh Imaging's global spec pages. Entries: the PENTAX K mount; GR III and GR IIIx (with their built-in lenses), PENTAX K-3 Mark III; HD PENTAX-DA★16-50mmF2.8ED PLM AW. Points to check include: the GR III's fastest shutter depends on aperture (1/2500 recorded); single-shot AF isn't named as a GR mode, so only continuous and manual are recorded; the K-3 Mark III states one ISO range (100 to 1,600,000) without a native/extended split, so its native maximum is left empty.

**Model change:** extended ISO may go to 3,280,000 (the D7500 extends to ISO 1,640,000); the native range stays capped at 819,200.

**Model change:** a body with no mechanical shutter leaves the mechanical fields null and records `electronicSlowestSeconds` and `electronicFastestSeconds`; the engine then plans with the electronic range and adds an `ELECTRONIC_SHUTTER_ONLY` note with its trade-offs (D8).

**Model change:** the lens's minimum aperture is now its own group with a value for each end (§3.3), because the pilot lens's sources state it separately and it changes along the zoom.

**How to verify an entry:** open each cited source, check every value in the groups that cite it, and resolve the points in `verification.notes`. Then set `status` to `VERIFIED` with `verifiedBy` and `verifiedOn`, and clear or update the notes. The tests check that only verified entries are offered in production, that no source is test data, and that every unverified entry says what to check.


## 14. Step 3 plan: saved equipment (approved 2026-12-18)

Step 3 delivers §6: kits saved to the account, recommendations by saved kit or catalogue id, and the screens that use them. It is split into two pull requests: **3a**, the backend, then **3b**, the screens.

### 14.1 Decisions

| # | Decision | Proposal |
|---|---|---|
| S1 | What a kit holds | One camera and one or more lenses, as in §6.1. Each is a catalogue reference or user-entered values. User-entered values take the same fields and validation as `POST /recommendations` today (`CameraInput`, `LensInput`). A camera with a built-in lens is saved with that lens only. |
| S2 | Limits | At most 10 kits per user and 10 lenses per kit. Nickname 1–40 characters, unique per user. Saving or changing kits shares the existing per-user rate limiter. |
| S3 | Compatibility at save | A catalogue lens must fit a catalogue body: same mount, and a coverage the mount accepts (§4.1, crop mode per §4.2). User-entered parts aren't checked against each other beyond today's rules, since there's no mount to compare. |
| S4 | Unverified entries | A kit can refer to a catalogue entry only when the server shows that entry, so `UNVERIFIED` entries only where `showUnverified` is on (dev and preview). If a kit refers to an entry the server doesn't show, the kit still loads, but that part reads "not available" and can't be used for recommendations. Entries are retired, never deleted, so a verified entry always resolves. |
| S5 | Empty production catalogue | Production has no verified entries until the owner verifies them, so every catalogue screen offers the existing alternatives: "Not listed? Enter your own camera and lens" and the generic profiles. Neither screen is hidden or presented as finished when the list is empty. |
| S6 | Default kit | At most one per user, enforced in the service. The first kit saved becomes the default. Deleting the default leaves none; the user picks another. |
| S7 | Recommendations | `equipment` gains two options: `{ "savedEquipmentId", "lensId" }` and `{ "cameraId", "lensId" }`. `lensId` names a catalogue lens or, for a saved kit, the kit's lens index. A saved kit is loaded with ownership in the lookup, so another user's kit is "not found". The response's equipment block gains `savedEquipmentId`, `cameraId`, `lensId` and each part's verification status. |
| S8 | Which kit the results screen uses | The browser remembers the last choice: generic, custom, or saved kit and lens. With no choice, the account's default kit is used, then the generic profile. |
| S9 | Moving browser gear (§6.3) | After sign-in, if this browser holds custom gear from Phase 5 and the account has no kits, the app offers to save it as a kit named "My camera". Saved → the browser copy is removed. Declined → the browser copy keeps working, and the offer isn't repeated in this browser. A generic choice holds nothing to move. |
| S10 | Deleting a kit | Permanent, after a confirmation that names the kit. A kit holds no images or personal data beyond the gear. |

### 14.2 Step 3a: backend

- **`user_equipment` collection** (§6.1), indexed on `userId`. It stores catalogue ids and user-entered values, never copied catalogue values, so corrections reach saved kits. `catalogueVersionAtSave` is kept for support.
- **`/equipment` API** (§6.2): list, create, read, replace, delete and set default. Repository lookups include `userId`, as `SceneAnalysisRepository` does.
- **Recommendations by id** (S7): resolving a saved kit or catalogue pair goes through the step 1 catalogue mapper. A catalogue body's evidence and notices (`UNVERIFIED_EQUIPMENT`, `EQUIPMENT_VALUES_FILLED`, `CROP_MODE`, `ELECTRONIC_SHUTTER_ONLY`) come through unchanged.
- **Tests:**
  - unit tests for kit validation, compatibility and the default rule;
  - integration tests for every endpoint, another user's kit giving 404, the limits, unverified entries with the flag on and off, and recommendations by saved kit and by catalogue pair.
- **Docs:** DATABASE-SCHEMA (`user_equipment`), API-SPECIFICATION, ARCHITECTURE, TESTING-STRATEGY, CHANGELOG.

### 14.3 Step 3b: screens

- **Onboarding** (manufacturer → body → lenses → nickname): offered after registration and from Home while the account has no kits; skippable. The body list filters by type and searches by name. The lens list shows only lenses that fit the body, and a built-in lens is chosen for the user. Each entry shows its verification badge with a link to its source.
- **Profile → My equipment:** replaces the "arrives in Phase 4" placeholder and the browser-only equipment settings. It lists kits, marks the default, and lets the user add, edit and delete them; adding uses the same flow as onboarding. Entering one's own camera and lens stays available, saved as a kit.
- **Picker on the results screen:** choose a kit and lens, a generic profile, or one's own gear; the recommendation reruns. The equipment summary shows each part's verification status.
- **Browser-to-account move** (S9).
- **Business logic** (kit choice, compatibility, request building) stays in `features/equipment`, outside components.
- **Tests:**
  - component tests for onboarding, My equipment, the picker and the move offer, including an empty catalogue and API errors;
  - a Playwright run from onboarding to a recommendation with a catalogue body (the preview's `showUnverified`, with entries labelled unverified).
- **Docs:** UI-DESIGN-GUIDE (the new screens), README, roadmap, CHANGELOG.

### 14.4 Not in step 3

- Verifying entries (step 2, the owner).
- Manufacturer mode names (step 4).
- Editing preferences: the Profile placeholder mentions them, but no plan covers them yet. The placeholder text will say so instead of promising Phase 4.
- Choosing a focal length per lens in a kit: the existing focal-length control stays as it is.

### 14.5 Step 3a as built

Step 3a delivered §14.2. These details differ from the plan:

| Plan | As built | Why |
|---|---|---|
| Recommendations name a kit lens by `lensId` (S7) | `lensIndex`, the lens's position in the kit; default 0 | Kit lenses have no id of their own; the position is what the kit response returns as `index` |
| Each part a catalogue reference or user-entered, in any mix (S1, §6.1) | A catalogue body takes catalogue lenses that fit it or lenses the user describes; a body the user describes takes only described lenses | There is no mount to check a catalogue lens against on a described body. A catalogue body with a described lens is the common case while the catalogue holds mostly kit lenses: the body's values and format are used, with no crop mode, since the lens's coverage isn't known. |
| Writes share the existing per-user rate limiter (S2) | Their own allowance, `scenesense.equipment.writes-per-user` (60 an hour) | There was no general per-user limiter, only the analysis allowance, which counts AI calls |
| The response gains each part's verification status (S7) | The existing `cameraSource` and `lensSource` carry it (`MANUFACTURER_VERIFIED`, `MANUFACTURER_UNVERIFIED`, `USER_INPUT`, `GENERIC`) | No second field saying the same thing |
| Default kit at most one, enforced in the service (§6.1) | The service, plus a partial unique index on `userId` where `defaultKit` is true | Two requests at the same moment can't both leave a default |

Kit and lens limits and the per-user allowance are configuration (`scenesense.equipment`). The frontend still sends only generic or user-entered equipment; the screens come in step 3b.

### 14.6 Step 3b as built

Step 3b delivered §14.3. These details differ from the plan or add to it:

| Plan | As built | Why |
|---|---|---|
| Kit lenses named by position only | The kit response also gives each lens's focal range (`focalLengthMinimumMm`, `focalLengthMaximumMm`) | The results screen asks for a focal length on a zoom; without the range a saved zoom would silently plan at its long end |
| Edit at a kit's own path | `/equipment/edit?id=…` | A dynamic path segment can't be prerendered under the signed-in layout; a query parameter keeps the route a static shell, like `/equipment/new?welcome=1` |
| A kit with a described camera | Holds that camera's one described lens; more lenses for it are a later change | The existing own-gear form describes a camera and a lens together |
| Profile placeholder says preferences come with Phase 4 | It says no phase plans editing preferences yet | No plan covers them (§14.4) |
| — | The Home screen's "Being built" list drops Phase 5's intents, which shipped in Phase 5 step 3 | It claimed finished work was still coming |

A remembered kit that is deleted or changed elsewhere is forgotten when a recommendation reports it missing, and the default kit or a fresh choice is used next. Sign-out clears the cached kits, so the next person on the device never sees them. The Playwright tests ran locally with an installed Chrome (`PLAYWRIGHT_CHANNEL=chrome`). The request bodies the app builds (a catalogue kit with a described lens, browser gear moved to the account) were also sent to a local API with the real catalogue: create, rename, make default and delete behaved as specified, and the responses parsed with the app's schemas.


## 15. Step 4 plan: manufacturer names (approved 2026-12-18)

Step 4 delivers §5: a recommendation for a catalogue camera shows the manufacturer's own name next to the neutral term, for example "Aperture priority (Av)" on a Canon body and "Evaluative metering (Matrix)" on a Nikon. Generic and user-entered equipment keep the neutral terms. The engine is unchanged: names are labels added to its output, never inputs to it.

### 15.1 Decisions

| # | Decision | Proposed |
|---|---|---|
| N1 | Which settings get names | **Shooting mode, focus mode and metering** (11 neutral terms). These names are stable across a manufacturer's current bodies. Focus areas and white balance presets vary by body and firmware and are named differently even within one manufacturer, so they stay neutral for now (§15.4). |
| N2 | Where names live | `manufacturers.v1.json`, listed in `index.v1.json`: per manufacturer, the name for each neutral term with the source it comes from. A camera entry may override a name when its own manual differs (for example "AI Servo AF" on Canon DSLRs against "Servo AF" on EOS R bodies). |
| N3 | Sources | The manual (or the manufacturer's online help guide) for a body in the catalogue, read in your Chrome as in step 2. The source records which page names the mode. A name is drafted `UNVERIFIED`, like every specification. |
| N4 | Unverified names | Treated like unverified entries (D4): hidden in production (`CATALOGUE_SHOW_UNVERIFIED=false`), so the neutral term shows alone until you verify the name. Shown with an "unverified" marker where unverified entries are shown. |
| N5 | When a name is shown | Only for a catalogue camera (picked directly or in a saved kit) whose manufacturer has a name for the recommended term and which supports that mode according to its entry. Never for generic or user-entered cameras, and never guessed from the camera's model name. |

### 15.2 Backend

- `manufacturers.v1.json`: `{ manufacturer, names: { exposureMode: { APERTURE_PRIORITY: { name: "Av", source } … }, focusMode: {…}, metering: {…} }, sources, verification }`. A camera entry gains an optional `names` block with the same shape for overrides.
- Startup validation (§3.4 rules): every manufacturer is listed once; names are non-blank and at most 40 characters; each cites a source of its own record; only known neutral terms; an override names a term the body supports.
- `ManufacturerNames` lookup in `photography/catalogue`: the camera's override, otherwise the manufacturer's name, otherwise none.
- Recommendation response: `SettingRecommendation` gains an optional `manufacturerTerm { name, sourceUrl, sourceTitle, verification }` for the three settings, filled by `RecommendationService` after the engine runs (the engine stays manufacturer-neutral). Alternatives that change the shooting mode get the same treatment. `display` keeps the neutral wording, so existing clients are unaffected.
- `GET /manufacturers` is unchanged.

### 15.3 Screens and drafting

- Results screen: a setting with a manufacturer name reads "Aperture priority (Av)", with the source link beside its existing evidence, and an "Unverified name" badge where it applies. Nothing changes for generic or user-entered gear.
- Drafting: one source per manufacturer from a body already in the catalogue (seven manuals), plus overrides where a catalogue body's manual uses a different name. About 77 names.
- Tests: validation (missing source, unknown term, override for an unsupported mode); lookup (override wins, no name for generic gear, unsupported mode gets none, unverified hidden when the flag is off); an IT for a recommendation with a catalogue kit showing names; component test for the results screen; captured-response contract fixture refreshed.
- Docs: API-SPECIFICATION (`manufacturerTerm`), DATABASE-SCHEMA (none; catalogue is repo files), ARCHITECTURE, TESTING-STRATEGY, UI-DESIGN-GUIDE, CHANGELOG, roadmap, and §16 "Step 4 as built".

### 15.4 Not in step 4

- Names for focus areas and white balance presets (they differ per body; a per-body list would be a larger catalogue change).
- Names in explanation text: explanations keep the neutral wording, so they read correctly for any camera.
- Menu paths ("Shooting menu 3 → Metering"): useful, but they differ per body and firmware and belong with the knowledge engine (Phase 6).

N1–N5 approved 2026-12-18. Phase 4 is then complete once step 4 is built and at least one body and lens per manufacturer is `VERIFIED`.

## 16. Step 4 as built

Step 4 delivered §15. These details differ from the plan:

| Plan | As built | Why |
|---|---|---|
| A camera entry may override a name in its own `names` block | Names for particular bodies live in the manufacturer's record (`bodies`: cameras, setting, term, name, source) | Keeps every name, its sources and its verification in one record the owner checks at once; camera files are unchanged |
| Alternatives that change the shooting mode get names too | Not done | Alternatives carry text, not a mode value, so there is nothing to attach a name to without parsing text |
| One manual per manufacturer | Specification pages or manuals, whichever names the modes in HTML; Canon's guide for the EOS R50, Nikon's Z50II reference guide, Sony α7 IV, Fujifilm X-T5, Panasonic G9 II, OM System OM-5 Mark II, Ricoh GR III and PENTAX K-3 Mark III pages | PDFs couldn't be read as text in the browser |
| About 77 names | 59 names plus 13 body names | Manual focus is left neutral everywhere (the engine rarely recommends it, and not every source names it); Canon's "Partial", Fujifilm's "Average" and similar modes have no neutral term; the sources don't name every term |

Notes for verification:

- **Canon:** focus mode names are given for the EOS R50 only. EOS DSLRs such as the 90D call continuous focus "AI Servo AF", but no source read here confirms it, so the 90D shows the neutral term. Its spec-sheet PDF could confirm it if downloaded and read locally, as in step 2.
- **Ricoh:** GR and PENTAX bodies name shooting and focus modes differently ("Program AE" against "Program", "Continuous AF" against "AF.C"), so those are given per body; metering names are the same on both pages.
- **Applied across bodies:** each manufacturer's usual names were read from one body's page and apply to its other catalogue bodies. Each record's `notes` says which; verification should confirm them per body, adding body names where a manual differs.
- Every name is `UNVERIFIED`, so production shows none until verified.

Tests: `ManufacturerNamesTest` (11), name assertions in `EquipmentIT` and `RecommendationIT`, a results-screen component test, the refreshed captured response in the contract test, and the Playwright onboarding test now checks "On your camera: Av".

### 16.1 Checklist for the names

For each manufacturer: open each cited page, check each name where shown, check the record's `notes`, then set `verification` to `VERIFIED` with `verifiedBy` and `verifiedOn`. **Verifying a record verifies its names for all of that maker's catalogue bodies**, though most were read from one body's page: once Canon's record is verified, an EOS 90D card shows “Av” from the EOS R50 guide as verified. Confirm the names apply to each body, or add a body name where its manual differs.

**CANON**

| Setting | Neutral term → name | Where |
|---|---|---|
| Shooting mode | PROGRAM → “P” | the guide's contents list |
| Shooting mode | APERTURE_PRIORITY → “Av” | the guide's contents list |
| Shooting mode | SHUTTER_PRIORITY → “Tv” | the guide's contents list |
| Shooting mode | MANUAL → “M” | the guide's contents list |
| Metering | EVALUATIVE → “Evaluative metering” | Specifications: “AF operation” and “Exposure control → Metering mode” rows |
| Metering | SPOT → “Spot metering” | Specifications: “AF operation” and “Exposure control → Metering mode” rows |
| Metering | CENTRE_WEIGHTED → “Center-weighted average” | Specifications: “AF operation” and “Exposure control → Metering mode” rows |
| Focus mode (canon-eos-r50) | SINGLE → “One-Shot AF” | Specifications: “AF operation” and “Exposure control → Metering mode” rows |
| Focus mode (canon-eos-r50) | CONTINUOUS → “Servo AF” | Specifications: “AF operation” and “Exposure control → Metering mode” rows |

**NIKON**

| Setting | Neutral term → name | Where |
|---|---|---|
| Shooting mode | PROGRAM → “P” | “Mode”, “Lens servo → Autofocus” and “Metering mode” rows |
| Shooting mode | APERTURE_PRIORITY → “A” | “Mode”, “Lens servo → Autofocus” and “Metering mode” rows |
| Shooting mode | SHUTTER_PRIORITY → “S” | “Mode”, “Lens servo → Autofocus” and “Metering mode” rows |
| Shooting mode | MANUAL → “M” | “Mode”, “Lens servo → Autofocus” and “Metering mode” rows |
| Focus mode | SINGLE → “AF-S” | “Mode”, “Lens servo → Autofocus” and “Metering mode” rows |
| Focus mode | CONTINUOUS → “AF-C” | “Mode”, “Lens servo → Autofocus” and “Metering mode” rows |
| Metering | EVALUATIVE → “Matrix metering” | “Mode”, “Lens servo → Autofocus” and “Metering mode” rows |
| Metering | CENTRE_WEIGHTED → “Center-weighted metering” | “Mode”, “Lens servo → Autofocus” and “Metering mode” rows |
| Metering | SPOT → “Spot metering” | “Mode”, “Lens servo → Autofocus” and “Metering mode” rows |
| Metering | HIGHLIGHT_WEIGHTED → “Highlight-weighted metering” | “Mode”, “Lens servo → Autofocus” and “Metering mode” rows |

**SONY**

| Setting | Neutral term → name | Where |
|---|---|---|
| Shooting mode | PROGRAM → “P” | “Exposure modes”, “Focus mode” and “Metering mode” rows |
| Shooting mode | APERTURE_PRIORITY → “A” | “Exposure modes”, “Focus mode” and “Metering mode” rows |
| Shooting mode | SHUTTER_PRIORITY → “S” | “Exposure modes”, “Focus mode” and “Metering mode” rows |
| Shooting mode | MANUAL → “M” | “Exposure modes”, “Focus mode” and “Metering mode” rows |
| Focus mode | SINGLE → “AF-S” | “Exposure modes”, “Focus mode” and “Metering mode” rows |
| Focus mode | CONTINUOUS → “AF-C” | “Exposure modes”, “Focus mode” and “Metering mode” rows |
| Metering | EVALUATIVE → “Multi-segment” | “Exposure modes”, “Focus mode” and “Metering mode” rows |
| Metering | CENTRE_WEIGHTED → “Center-weighted” | “Exposure modes”, “Focus mode” and “Metering mode” rows |
| Metering | SPOT → “Spot” | “Exposure modes”, “Focus mode” and “Metering mode” rows |
| Metering | HIGHLIGHT_WEIGHTED → “Highlight” | “Exposure modes”, “Focus mode” and “Metering mode” rows |

**FUJIFILM**

| Setting | Neutral term → name | Where |
|---|---|---|
| Shooting mode | PROGRAM → “P” | “Exposure Mode”, “Focus Mode” and “Exposure control → Light metering” rows |
| Shooting mode | APERTURE_PRIORITY → “A” | “Exposure Mode”, “Focus Mode” and “Exposure control → Light metering” rows |
| Shooting mode | SHUTTER_PRIORITY → “S” | “Exposure Mode”, “Focus Mode” and “Exposure control → Light metering” rows |
| Shooting mode | MANUAL → “M” | “Exposure Mode”, “Focus Mode” and “Exposure control → Light metering” rows |
| Focus mode | SINGLE → “Single AF” | “Exposure Mode”, “Focus Mode” and “Exposure control → Light metering” rows |
| Focus mode | CONTINUOUS → “Continuous AF” | “Exposure Mode”, “Focus Mode” and “Exposure control → Light metering” rows |
| Metering | EVALUATIVE → “Multi” | “Exposure Mode”, “Focus Mode” and “Exposure control → Light metering” rows |
| Metering | SPOT → “Spot” | “Exposure Mode”, “Focus Mode” and “Exposure control → Light metering” rows |
| Metering | CENTRE_WEIGHTED → “Center Weighted” | “Exposure Mode”, “Focus Mode” and “Exposure control → Light metering” rows |

**PANASONIC**

| Setting | Neutral term → name | Where |
|---|---|---|
| Shooting mode | PROGRAM → “P” | “Mode dial”, “Focus mode” and “Metering mode” rows |
| Shooting mode | APERTURE_PRIORITY → “A” | “Mode dial”, “Focus mode” and “Metering mode” rows |
| Shooting mode | SHUTTER_PRIORITY → “S” | “Mode dial”, “Focus mode” and “Metering mode” rows |
| Shooting mode | MANUAL → “M” | “Mode dial”, “Focus mode” and “Metering mode” rows |
| Focus mode | SINGLE → “AFS” | “Mode dial”, “Focus mode” and “Metering mode” rows |
| Focus mode | CONTINUOUS → “AFC” | “Mode dial”, “Focus mode” and “Metering mode” rows |
| Metering | EVALUATIVE → “Multiple” | “Mode dial”, “Focus mode” and “Metering mode” rows |
| Metering | CENTRE_WEIGHTED → “Center Weighted” | “Mode dial”, “Focus mode” and “Metering mode” rows |
| Metering | SPOT → “Spot” | “Mode dial”, “Focus mode” and “Metering mode” rows |
| Metering | HIGHLIGHT_WEIGHTED → “Highlight Weighted” | “Mode dial”, “Focus mode” and “Metering mode” rows |

**OM_SYSTEM**

| Setting | Neutral term → name | Where |
|---|---|---|
| Shooting mode | PROGRAM → “P” | the page's list of shooting modes |
| Shooting mode | APERTURE_PRIORITY → “A” | the page's list of shooting modes |
| Shooting mode | SHUTTER_PRIORITY → “S” | the page's list of shooting modes |
| Shooting mode | MANUAL → “M” | the page's list of shooting modes |
| Focus mode | SINGLE → “S-AF” | the S-AF and C-AF headings |
| Focus mode | CONTINUOUS → “C-AF” | the S-AF and C-AF headings |
| Metering | EVALUATIVE → “Digital ESP metering” | “Exposure control → Metering system” row |
| Metering | CENTRE_WEIGHTED → “Center weighted averaging metering” | “Exposure control → Metering system” row |
| Metering | SPOT → “Spot metering” | “Exposure control → Metering system” row |

**RICOH**

| Setting | Neutral term → name | Where |
|---|---|---|
| Metering | EVALUATIVE → “Multi-segment” | “Exposure Mode”, “Focus Mode” and “Metering Mode” rows |
| Metering | CENTRE_WEIGHTED → “Center-weighted” | “Exposure Mode”, “Focus Mode” and “Metering Mode” rows |
| Metering | SPOT → “Spot” | “Exposure Mode”, “Focus Mode” and “Metering Mode” rows |
| Metering | HIGHLIGHT_WEIGHTED → “Highlight-weighted” | “Exposure Mode”, “Focus Mode” and “Metering Mode” rows |
| Shooting mode (ricoh-gr-iii, ricoh-gr-iiix) | PROGRAM → “Program AE” | “Exposure Mode”, “Focus Mode” and “Metering Mode” rows |
| Shooting mode (ricoh-gr-iii, ricoh-gr-iiix) | APERTURE_PRIORITY → “Aperture Priority AE” | “Exposure Mode”, “Focus Mode” and “Metering Mode” rows |
| Shooting mode (ricoh-gr-iii, ricoh-gr-iiix) | SHUTTER_PRIORITY → “Shutter Priority AE” | “Exposure Mode”, “Focus Mode” and “Metering Mode” rows |
| Shooting mode (ricoh-gr-iii, ricoh-gr-iiix) | MANUAL → “Manual Exposure” | “Exposure Mode”, “Focus Mode” and “Metering Mode” rows |
| Focus mode (ricoh-gr-iii, ricoh-gr-iiix) | CONTINUOUS → “Continuous AF” | “Exposure Mode”, “Focus Mode” and “Metering Mode” rows |
| Shooting mode (pentax-k-3-mark-iii) | PROGRAM → “Program” | “Exposure Mode”, “AF mode” and “Metering” rows |
| Shooting mode (pentax-k-3-mark-iii) | APERTURE_PRIORITY → “Aperture Priority” | “Exposure Mode”, “AF mode” and “Metering” rows |
| Shooting mode (pentax-k-3-mark-iii) | SHUTTER_PRIORITY → “Shutter Priority” | “Exposure Mode”, “AF mode” and “Metering” rows |
| Shooting mode (pentax-k-3-mark-iii) | MANUAL → “Manual” | “Exposure Mode”, “AF mode” and “Metering” rows |
| Focus mode (pentax-k-3-mark-iii) | SINGLE → “AF.S” | “Exposure Mode”, “AF mode” and “Metering” rows |
| Focus mode (pentax-k-3-mark-iii) | CONTINUOUS → “AF.C” | “Exposure Mode”, “AF mode” and “Metering” rows |
