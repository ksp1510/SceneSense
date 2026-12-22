# SceneSense: Phase 6 plan (knowledge base and Learning Centre)

**Status:** approved by the owner on 2026-12-18: K1–K10 as proposed; the owner confirms written permission to use the Handbook; step 6e is included. Steps 6a, 6b, 6c and 6e merged; 6d built and checked against Atlas.
**Inputs:** [PROJECT-INSTRUCTIONS](PROJECT-INSTRUCTIONS.md) §3.B (photography knowledge engine), §6 (Learn, screen 11), §8 (knowledge base), §10 (interfaces for knowledge providers); [PRD](PRD.md) §3.E (Learning Centre), FR-07, §6.3; [TDD](TDD.md) §5 step 5, §8, §10 (knowledge endpoints); [KNOWLEDGE-BASE-DESIGN](KNOWLEDGE-BASE-DESIGN.md); [ADR-0004](adr/0004-atlas-local-for-development.md).

## 1. Goal and scope

SceneSense has two of its three intelligence layers: scene analysis (Phase 3) and the deterministic settings engine (Phase 5). Each setting already carries a templated explanation from the engine's versioned data. The third layer, the photography knowledge engine, doesn't exist yet. The Learn tab is a placeholder, and no explanation cites a source.

Phase 6 builds that third layer. It gives SceneSense **a reviewed, versioned body of photography knowledge with sources**, and **retrieval that finds the right passages for a question, a setting or a scene**. Users meet it in three places:

- the **Learning Centre**;
- **"Learn more" links** under each recommended setting;
- **related reading** for the scene on the results screen.

**The knowledge engine never sets or changes a camera setting.** It explains; the engine calculates (PROJECT-INSTRUCTIONS §3, "keep these systems independent").

**In scope**

- A source registry with licence and permission status for each source. Nothing is ingested without permission (TDD §8.5).
- SceneSense guides for the PRD §3.E topics, written for SceneSense and reviewed by the owner.
- Ingestion:
  - parse the guides;
  - chunk them by section;
  - tag each chunk with topic, setting, intent, scene and challenge;
  - embed the chunks with OpenAI;
  - store them with a content hash, so unchanged chunks are never embedded again.
- Retrieval behind a `KnowledgeRetriever` interface:
  - semantic similarity plus keyword search, fused into one ranking;
  - filters by topic, manufacturer and model;
  - official documentation ranked first for model-specific questions.
- Source attribution on every passage shown.
- Learning Centre screens: topics, a guide, search.
- "Learn more" on each setting, and related reading for the scene.
- Embedding usage and cost tracked in `ai_usage`.

**Not in Phase 6**

| Item | Where |
|---|---|
| Ingesting the *Digital Photography & Camera Master Handbook* | **In scope since approval:** the owner confirmed written permission on 2026-12-18 (§10). Ingested once its file is supplied; registered as `PERMISSION_GRANTED`. |
| Copying manufacturer manuals into the database | Not planned (K1): manuals are linked with page references. Model-specific names already come from the catalogue (Phase 4 step 4). |
| Changing settings from retrieved text | Never (§1) |
| Personal learning plans (PRD §8) | Future |

## 2. Decisions

| # | Decision | Proposed | Why |
|---|---|---|---|
| K1 | Sources for Phase 6 | (1) **SceneSense guides:** Markdown files written for SceneSense, owned by the project. (2) **The Handbook:** registered, but **not ingested until the owner confirms in writing that SceneSense may use it**; recorded in the source registry. (3) **Manufacturer manuals:** **references only** (title, URL, page or section), shown as "In your camera's manual", with no manual text stored. | We hold the rights to our own guides. The Handbook's rights are unconfirmed (roadmap decision 3). Manuals are copyrighted and often restricted; TDD §8.5 says to prefer links over redistribution. |
| K2 | Who writes the guides, and their status | Claude drafts them from general photography knowledge in the house style. Each starts as **`DRAFT`**, and the owner (or an expert they choose) reviews it before it becomes **`REVIEWED`**. A guide cites public references where it states a technical fact. | Matches how the catalogue was drafted and verified (Phase 4). "Never present mock content as production." |
| K3 | Showing drafts | **Shown, with a visible "Not yet reviewed" label.** A setting `scenesense.knowledge.show-drafts` (true by default) can hide them. | Educational text carries less risk than equipment specifications, which are hidden in production when unverified. An empty Learn tab until review would block testing. The owner can switch drafts off for launch. |
| K4 | Where guides live | **Versioned Markdown files in the repo** (`backend/src/main/resources/knowledge/guides/*.md`) with front matter: slug, title, topic, tags, sources, status, version. A build test checks them, like `CatalogueDataTest`. | Reviewed through pull requests with history, like the catalogue (ADR-0009). Nothing to edit in production. |
| K5 | Chunking | **One chunk per section** (each `##` heading), split at about 400 tokens on paragraph boundaries. Each chunk keeps the guide, heading, anchor, tags and source. | Guides are written in sections that each answer one question, so a section is the natural unit to cite and link to. |
| K6 | Embeddings | **OpenAI embeddings through the existing OpenAI client** (ADR-0007). The model is configurable (`OPENAI_EMBEDDING_MODEL`, default `text-embedding-3-small`, 1,536 dimensions). Chunks are embedded at ingestion only when their content hash or the model changes. Each call is recorded in `ai_usage` (new operation `EMBEDDING`). | At $0.02 per million tokens, about 40,000 tokens of guides cost under $0.01 to embed. Hashing makes redeploys free. |
| K7 | Retrieval and where vectors are searched | A `KnowledgeRetriever` interface with two implementations:<br>(a) **In-memory:** cosine similarity over the loaded chunks plus keyword scoring, fused by reciprocal rank. Used in local development, tests and the free deployment.<br>(b) **Atlas Vector Search** (`$vectorSearch` plus `$search`, same fusion), selected with `KNOWLEDGE_RETRIEVER=atlas` once the index exists.<br>A new ADR records this; it amends ADR-0004 for machines without Docker. | Hundreds of chunks fit easily in memory (about 2 MB of vectors). This machine runs MongoDB 7.0 without Docker, so the Atlas local image isn't available, and the free Atlas tier allows only three search or vector indexes in total. The interface keeps Atlas a configuration switch when the corpus grows. |
| K8 | Generated answers ("Ask SceneSense") | **Not in the core of Phase 6. Optional step 6e**, if the owner wants it: a typed question is answered by the Responses API **only from retrieved passages, with citations**, refusing when they don't cover it. Rate-limited, with cost tracked. | Retrieval with attribution delivers FR-07 without a paid model call per question. Generation adds cost and the risk of unsupported claims, so it should be a deliberate choice. |
| K9 | Linking knowledge to recommendations | **Deterministic tags, not a model.** Each setting in a recommendation gets up to two `learnMore` links, chosen from guide sections tagged with that setting and, where tagged, the intent or scene challenge. Related reading for a scene uses retrieval with a query built from the scene facts and intent (TDD §5 step 5). | Free, fast and reviewable: the same scene and intent always give the same links. The response field is optional and defaulted, so saved snapshots from Phase 7 still parse. |
| K10 | Limits | Search: per-user allowance (`KNOWLEDGE_SEARCH_PER_USER_PER_HOUR`, default 120), queries ≤ 200 characters, 10 results. Searches fall back to keyword only when embeddings aren't configured or OpenAI fails. | Each semantic search embeds the query, which is a tiny but real paid call. The keyword fallback keeps Learn working offline and in tests. |

## 3. Data

### 3.1 Source registry (`knowledge/sources.v1.json`, in the repo)

| Field | Notes |
|---|---|
| `id` | e.g. `scenesense-guides`, `master-handbook`, `canon-eos-r50-manual` |
| `title`, `publisher` | |
| `type` | `SCENESENSE_GUIDE`, `HANDBOOK`, `MANUFACTURER_MANUAL`, `MANUFACTURER_PAGE`, `REFERENCE` |
| `url`, `version`, `published` | Where available |
| `licence` | `OWNED`, `PERMISSION_GRANTED`, `LINK_ONLY`, `PERMISSION_PENDING` |
| `ingest` | true only for `OWNED` or `PERMISSION_GRANTED`; checked by the build test |
| `manufacturer`, `cameraModels` | For model-specific sources |
| `verification` | `DRAFT` / `REVIEWED` (guides), `UNVERIFIED` / `VERIFIED` (references) |

### 3.2 `knowledge_chunks` (new collection)

| Field | Type | Notes |
|---|---|---|
| `_id` | string | `guideSlug#anchor#n`, stable across ingestions |
| `sourceId`, `guideSlug`, `guideVersion` | string | |
| `heading`, `anchor` | string | For links to the section |
| `text` | string | The section text, as shown |
| `tags` | object | `topics`, `settings`, `intents`, `sceneCategories`, `challenges`, `manufacturer`, `cameraModels` |
| `verification` | string | From the guide |
| `contentHash` | string | SHA-256 of the text and heading |
| `embedding` | double[] \| null | Null until embedded |
| `embeddingModel` | string \| null | |
| `ingestedAt` | date | |

| Index | Keys |
|---|---|
| `ix_knowledge_chunks_guide` | `{ guideSlug: 1 }` |
| Atlas only (6d) | Vector index on `embedding` with filters on `tags.topics`, `tags.manufacturer`, `verification`; search index on `text` and `heading` |

Ingestion runs at startup (`scenesense.knowledge.ingest-on-startup`, default true):
- it upserts changed chunks, deletes chunks of removed sections, and embeds those without a current embedding;
- if OpenAI isn't configured, chunks are stored without embeddings and retrieval uses keywords only.

`ai_usage` gains the operation `EMBEDDING` with no `analysisId`.

### 3.3 Recommendation response (optional field)

`settings[].learnMore`: `[{ guideSlug, anchor, title, heading }]`, defaulted to `[]` (K9). No change to any value or explanation.

## 4. API

| Method | Path | Purpose |
|---|---|---|
| GET | `/knowledge/topics` | The PRD §3.E topics with their guides: slug, title, summary, status |
| GET | `/knowledge/guides/{slug}` | One guide: sections (heading, anchor, text), sources with links, status, version |
| GET | `/knowledge/search?q=…&topic=…` | Up to 10 passages: guide, heading, anchor, excerpt, source, status, and whether the match was semantic or keyword only |
| GET | `/knowledge/related?sceneAnalysisId=…&intent=…` | Up to 3 sections for the user's scene (owner only, like analyses) |
| GET | `/knowledge/sources/{id}` | Source metadata, licence and verification (TDD §10) |

All are signed in. Topics and guides are cacheable; search and related are rate-limited (K10). `POST /recommendations` and saved snapshots gain `learnMore` (§3.3).

## 5. Screens

- **Learn** (`/learn`): a search box and the topics as cards (exposure triangle, aperture, shutter speed, ISO, focus, metering, white balance, composition, lighting, landscape, portrait, wildlife, night, macro, workflows). Draft guides carry "Not yet reviewed".
- **Guide** (`/learn/guide?slug=…`): sections with anchors, a sources list at the end, the status and version, and "Related settings" links back to the Analyzer.
- **Search results:** passages with their guide and section, and the source. A note appears when only keyword matching was available.
- **Results screen** (Analyzer, History, saved settings): "Learn more" under each setting's explanation, opening the guide at that section; "Related reading" (up to three sections) under the settings.
- **Manufacturer references:** where a catalogue camera has a manual reference, "In your camera's manual: section, page" links out (K1).

## 6. Steps

| Step | Delivers | Depends on |
|---|---|---|
| 6a. Knowledge backend | Source registry; guide format, loader and build test; chunker; embedding client and usage tracking; startup ingestion with hashing; in-memory retriever (vector plus keyword, fused); `/knowledge` topics, guides, search, sources; the ADR | Phases 1 and 3 (OpenAI client) |
| 6b. Guides | Drafts for the PRD topics, all `DRAFT`, with sources where facts are stated; the owner's review checklist | Guide format from 6a (can run alongside) |
| 6c. Learning Centre and links | Learn, guide and search screens; `learnMore` on settings; related reading; manufacturer manual references | 6a, 6b |
| 6d. Atlas Vector Search | The Atlas retriever, index definitions, deployment steps; checked against the owner's Atlas cluster | 6a; the owner's Atlas access |
| 6e. Ask SceneSense (approved, K8) | Grounded answers with citations, refusal when not covered, rate limit, cost tracking | 6a–6c; the owner's decision |

## 7. Tests

- **Backend unit:**
  - chunker splits and anchors;
  - tag parsing and the guide build test (front matter, sources exist, nothing ingested without permission);
  - fusion ranking;
  - in-memory retriever recall on a fixture set of questions;
  - keyword fallback;
  - deterministic `learnMore` choice.
- **Backend integration:**
  - ingestion is idempotent and re-embeds only changed chunks (embedding client mocked);
  - usage is recorded;
  - endpoints are signed-in only, and related reading is owner-only;
  - search limits and rate limit;
  - OpenAI failure falls back to keyword results.
- **Retrieval evaluation:** a versioned set of about 40 questions with the sections that should come back, run in CI against stored embeddings, reporting recall@3. It starts Phase 8's evaluation set.
- **Frontend:** Learn, guide and search states (loading, empty, error, keyword-only note, draft label); Learn more and related reading on the results screen.
- **Playwright:** Learn → search → open a guide at a section; results → Learn more, with the API mocked from captured responses.

## 8. Documents to update

KNOWLEDGE-BASE-DESIGN (replace the stub), the new ADR, API-SPECIFICATION, DATABASE-SCHEMA, AI-PROMPTS (embeddings; 6e's prompt if chosen), ARCHITECTURE, TESTING-STRATEGY, `.env.example`, DEPLOYMENT (6d), CHANGELOG, README and the roadmap. Add "as built" notes to this plan after each step.

## 9. Risks

| Risk | Mitigation |
|---|---|
| Drafted guides contain a wrong technical claim | `DRAFT` label, owner review before `REVIEWED`, sources for stated facts, `show-drafts` switch (K2, K3) |
| Copyright: manuals or the Handbook used without permission | Registry with `ingest` checked by the build test; manuals link-only (K1) |
| Retrieval returns weak passages | Evaluation set with recall@3 in CI; tags as a deterministic backstop for Learn more (K9) |
| Embedding calls fail or the key is missing | Keyword fallback; ingestion stores chunks without vectors and embeds them later (K6, K10) |
| Free Atlas allows only three search or vector indexes | In-memory retrieval until it's needed; 6d uses two indexes (K7) |
| Knowledge text drifts from the engine's explanations | Guides explain principles; values come only from the engine; Learn more links sit under the engine's own explanation |

## 10. Owner decisions (2026-12-18)

1. **K1–K10:** approved as proposed.
2. **The Handbook:** the owner confirms SceneSense has written permission to use it. It is registered as `PERMISSION_GRANTED`, and the owner keeps the permission on file. **Still needed:** the Handbook file itself (none was found in the repository or the owner's usual folders). Its text is ingested with page numbers and shown with attribution. Like the guides, it is cited, never used to set values.
3. **Step 6e (Ask SceneSense):** included, at the end of Phase 6.

## 11. As built

### Step 6a (2026-12-20)

Built as planned in §2–§4, with these differences:

- **Field names:**
  - Chunks carry `status` (`DRAFT`/`REVIEWED`) rather than `verification`.
  - The scene tag is `scenes` rather than `sceneCategories`.
  - Chunks have no `manufacturer` or `cameraModels` tags yet: no model-specific source is ingested.
- **Guide format:**
  - Tags go in the heading: `## Title {#anchor settings=… intents=… scenes=… challenges=…}`.
  - Text is plain: paragraphs and `- ` bullets only, so nothing needs sanitising.
- **Index:** `ix_knowledge_chunks_guide` is `{ guideSlug: 1, anchor: 1 }`.
- **Embedding model name:** passages record the *configured* model, so a versioned name in OpenAI's reply can't trigger re-embedding at every start.
- **Query embeddings:**
  - use a separate client with a 3-second timeout (`OPENAI_EMBEDDING_QUERY_TIMEOUT`) and no retries, so a slow OpenAI falls back to keywords quickly;
  - ingestion keeps the normal timeout and retries.
- **Startup without MongoDB:** if MongoDB is unreachable at startup, the application still starts and the first search retries loading (`KnowledgeIndex`).
- **Deferred:**
  - `GET /knowledge/related` moves to step 6c with `learnMore`, where it is first used;
  - the retrieval evaluation set needs the 6b guides.
- **No guides ship yet.** The index lists the 15 topics and no guide files. Tests use mock guides in `src/test/resources/knowledge-fixture/`.
- **ADR:** [ADR-0010](adr/0010-in-memory-retrieval-first.md) records in-memory retrieval first and amends ADR-0004.

### Step 6b (2026-12-20)

- **Guides:** 15, one per PRD topic, all `DRAFT`. The house style is plain text in sections that each answer one question. Every section is tagged with settings, intents, scenes and challenges.
- **Sources:** the guides cite 20 Wikipedia pages, registered as `REFERENCE`, `LINK_ONLY`. Claude checked each stated fact against its page on 2026-12-20 and recorded the facts in each source's `note`. Where a page only partly supported a draft claim, the guide was worded to match the page:
  - the tungsten figures in the white balance guide;
  - the crop factor in the reciprocal rule, which comes from the stabilisation page.
- **Statements about SceneSense:** the motion minimums, aperture starting points, stabilisation cap, diffraction limit and ISO warning were checked against `heuristics.v1.json` and the engine code.
- **Owner review:** [KNOWLEDGE-REVIEW-CHECKLIST](KNOWLEDGE-REVIEW-CHECKLIST.md) lists, for each guide, the uncited statements and the statements about SceneSense to check.
- **Evaluation:** 42 questions in `src/test/resources/knowledge-eval/questions.v1.json`.
  - `RetrievalEvaluationTest` measures keyword recall@3: 0.90 on 2026-12-20, with a floor of 0.85.
  - Semantic recall needs real embeddings and is measured with the owner's key.
- **Build test:** `KnowledgeDataTest` now also requires a guide for every topic and at least one cited `https` reference per guide.

### Step 6c (2026-12-20)

- **Screens:** Learn (`/learn`, search kept in `?q=`), guide (`/learn/guide?slug=…#section`), "Learn more" under every setting, and related reading on the results and saved-settings screens.
- **Learn more (K9):** deterministic, from tags. The rules were tightened after checking real responses, so a link must match the setting and something about the scene or intent, or come from the setting's own guide. Genre guides count only for their own scenes or the chosen intent. Details are in KNOWLEDGE-BASE-DESIGN.
- **Related reading:** retrieval plus tag-matched sections, ranked by tags. The query is built from enum words, never the user's text. Query embeddings are cached by text.
- **Not built:**
  - **"In your camera's manual" references:** only two catalogue cameras cite a manual, and none with sections or pages, so this needs verified page references (owner data) first.
  - **"Related settings" links from a guide back to the Analyzer:** left out because a guide has no scene to apply settings to.
- **Checked against a real API** with the draft guides, at 390 px: Learn, a search and a guide at its section; then an analysis's settings with Learn more links (Aperture: "Sharpness across the frame", "Three controls, one brightness") and three related sections; and a Learn more link opening the guide at its section.

### Step 6e (2026-12-20)

- **Endpoint:** `POST /knowledge/ask`. It's a POST so questions stay out of URLs and logs, and questions are never stored. The plan named no endpoint for 6e.
- **Grounding enforced in code:**
  - Strict Structured Outputs; every paragraph must cite passage labels.
  - Labels past the passages sent are dropped, then uncited paragraphs. An answer left with nothing is NOT_COVERED.
  - No passages found → NOT_COVERED with no model call.
  - The prompt forbids settings for the user's own scene and sends them to the Analyzer.
- **Configuration:** `OPENAI_ANSWER_MODEL` defaults to the scene-analysis model and its prices. Prices are never borrowed for a different model. 30 s timeout, one retry, 3,000 output tokens.
- **Limits:** 20 questions per user per hour (`KNOWLEDGE_ASK_PER_USER_PER_HOUR`), separate from search. 3–300 characters.
- **Usage:** `ai_usage` operation `KNOWLEDGE_ANSWER` for every outcome, including failures.
- **Screen:** `/learn/ask`, linked from Learn. It shows the cited paragraphs, numbered sources linking to the guide sections, a notice when any cited guide isn't reviewed, "not covered" with a search link, and the 503 and 429 messages.
- **Checked:**
  - Unit tests on canned replies.
  - Integration tests with the provider mocked.
  - The real API and web app with no OpenAI key: the 503 message shows on `/learn/ask` at 390 px.
- **Privacy and accounts:** questions aren't stored, logged or kept in the query-embedding cache; a disabled account can't ask.
- **Real check (owner's key, approved 2026-12-20):**
  - Ingestion embedded all 76 passages.
  - Hybrid recall@3 is 0.98 (41 of 42), against 0.90 with keywords only.
  - 10 questions: six cited answers whose claims matched their sections, three correctly not covered, and an injection attempt that still gave only cited principles. Details are in AI-PROMPTS.
  - The real answer is now used in the Playwright test; component tests still use mock data.
- **Watch:** incomplete answers if a high reasoning effort is inherited (see AI-PROMPTS).

### Step 6d (2026-12-22)

- **Retriever:** `AtlasKnowledgeRetriever` (`KNOWLEDGE_RETRIEVER=atlas`): `$vectorSearch` plus `$search`, fused by reciprocal rank exactly like memory, with the same filters and similarity floor. Details are in KNOWLEDGE-BASE-DESIGN.
- **Indexes:** two Atlas search indexes, defined in `knowledge/atlas/*.json` and created by the API at startup when missing. Existing ones are never changed.
- **Fallback:** the in-memory copy answers when Atlas can't search. This keeps Learn working while indexes build, but memory use doesn't shrink yet (ADR-0010 updated).
- **Atlas check:** checked on 2026-12-22 against an Atlas cluster (MongoDB Atlas, scratch database `scenesense_6d_check`, dropped afterwards):
- At startup the app created both indexes; they were queryable within about 20 seconds.
- The 42 evaluation searches all ran in Atlas, with no fallback. Recall@3 was **0.98 (41 of 42)**, the same as in memory, at about 0.75 s per search from India, query embedding included. The one miss differed: "How do aperture, shutter speed and ISO work together?" ranked the guide's ISO section first.
- The topic filter returned only that topic's guide. The drafts filter returned nothing when only reviewed guides were allowed, as expected while every guide is a draft.
- OpenAI usage: 44 embedding calls (one for the 76 passages, 43 queries), 5,813 tokens.
- **Which cluster:** the check reached a cluster through the connection string the owner put in `.env`. That cluster has no `SceneSense` database, so it is probably another project's Cluster0, not the deployed one. Nothing was left on it. The deployed cluster's indexes get created when Render switches to `atlas` (DEPLOYMENT §6a).
- **Default unchanged:** memory stays the default; switching is the owner's choice.
