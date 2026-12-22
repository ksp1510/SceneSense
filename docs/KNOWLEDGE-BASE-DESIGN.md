# SceneSense Knowledge Base Design

**Status:** Steps 6a (backend), 6b (15 draft guides) 6c (Learning Centre screens, Learn more links, related reading), 6d (Atlas Vector Search) and 6e (Ask SceneSense) built and checked with real OpenAI calls. The plan and the owner's decisions K1–K10 are in [PHASE-6-PLAN](PHASE-6-PLAN.md).

The knowledge engine explains. It never produces or changes a camera setting: values come from the photography engine (PROJECT-INSTRUCTIONS §3).

## Sources and permission (K1)

`backend/src/main/resources/knowledge/sources.v1.json` lists every source with its licence:

| Licence | Text stored and searched? |
|---|---|
| `OWNED` | Yes (SceneSense's own guides) |
| `PERMISSION_GRANTED` | Yes, once the file is supplied and read |
| `LINK_ONLY` | No: cited and linked only (manufacturer manuals) |
| `PERMISSION_PENDING` | No |

Loading fails if a source is marked `ingest: true` without `OWNED` or `PERMISSION_GRANTED`, or if a guide's first source isn't ingestable. The *Digital Photography & Camera Master Handbook* is registered as `PERMISSION_GRANTED` (owner, 2026-12-18) with `ingest: false` until its file is supplied.

## Guides (K2–K4)

`knowledge/index.v1.json` lists the Learning Centre's 15 topics (PRD §3.E) and the guide files: one guide per topic, all `DRAFT` until the owner reviews them ([KNOWLEDGE-REVIEW-CHECKLIST](KNOWLEDGE-REVIEW-CHECKLIST.md)). Each cites public references (Wikipedia pages, `LINK_ONLY`) for the facts it states. Claude checked each fact against its page on 2026-12-20, and the checked facts are recorded in each source's `note`. A guide is Markdown with front matter:

```
---
slug: aperture
title: Aperture
topic: APERTURE
summary: One sentence for the topic card.
status: DRAFT
version: 1
sources: scenesense-guides, some-reference
---

## What aperture does {#what-aperture-does settings=APERTURE intents=BOKEH,PORTRAIT}

Paragraphs, and "- " bullets (an indented line continues a bullet).
```

- **Allowed:** `##` headings with an anchor and optional tags, paragraphs, and `- ` bullets.
- **Refused, with file and line:**
  - inline markup, links, HTML, tables, numbered lists, quotes and other heading levels;
  - unknown front-matter keys;
  - unknown tag values;
  - sections with no text.
- **Tag values:** the engine's and the scene schema's enum names: `settings` (`Setting`), `intents` (`CreativeIntent`), `scenes` (`SceneCategory`) and `challenges` (`Challenge`).
- **Plain text only**, so nothing needs sanitising before it is shown.
- **Status:**
  - `DRAFT` guides are shown with "Not yet reviewed" (K3).
  - `KNOWLEDGE_SHOW_DRAFTS=false` hides them.
- **Build test:** `KnowledgeDataTest` loads the shipped files.

## Ingestion

At startup (`KNOWLEDGE_INGEST_ON_STARTUP`, default true), `KnowledgeIngestor`:

1. **Chunks.** Each section becomes one passage (K5). A section over 1,600 characters (about 400 tokens) is split between paragraphs and lists, never inside one. Ids are `slug#anchor#n`.
2. **Compares.** Each passage's SHA-256 of heading and text is compared with what's stored.
3. **Saves.** New and changed passages are saved, and passages of removed sections are deleted. A change only to tags, status or version keeps the stored embedding.
4. **Embeds.** Every passage without an embedding from the configured model is embedded, in batches of 100.

**Embeddings (K6):**
- `POST /v1/embeddings` through the shared OpenAI client, with `OPENAI_EMBEDDING_MODEL` (default `text-embedding-3-small`, 1,536 dimensions).
- Passages record the configured model name, so a redeploy with unchanged guides costs nothing, and changing the model re-embeds everything once.
- Each call writes an `ai_usage` record with operation `EMBEDDING`: no user for ingestion, the searching user for queries.
- If embedding fails, the remaining passages stay without vectors and are tried again at the next start.
- Without an OpenAI key, passages are stored without embeddings.

## Retrieval (K7, K10)

`KnowledgeRetriever` has one implementation so far: in memory ([ADR-0010](adr/0010-in-memory-retrieval-first.md)).

- **Semantic:**
  - cosine similarity between the query's embedding and each passage's;
  - below 0.25 is not a match.
- **Keyword:**
  - BM25 (k1 1.2, b 0.75) over accent-folded, lower-case words, without stopwords and plural endings;
  - the heading is counted twice.
- **Fusion:**
  - the top 50 of each ranking are fused by reciprocal rank (k = 60);
  - ties are broken by passage id, so results are deterministic.
- **Filters:**
  - topic;
  - drafts, when hidden.
- **Query embedding:**
  - a separate client with a 3-second read timeout (`OPENAI_EMBEDDING_QUERY_TIMEOUT`) and no retries;
  - if it fails or isn't configured, search uses keywords only and the response says `mode: KEYWORD_ONLY`.
- **Privacy:** with an OpenAI key, the search text is sent to OpenAI to be embedded. The query text is not stored or logged: `ai_usage` records only tokens, cost and outcome.
- **Limits:**
  - queries of 2–200 characters;
  - up to 10 results;
  - `KNOWLEDGE_SEARCH_PER_USER_PER_HOUR` (default 120).

### Atlas Vector Search (step 6d)

`KNOWLEDGE_RETRIEVER=atlas` selects `AtlasKnowledgeRetriever`:

- **Meaning:** `$vectorSearch` on the `knowledge_vector` index (cosine, 1,536 dimensions, 150 candidates, best 50). Atlas reports cosine as `(1 + cos) / 2`, so the in-memory floor of 0.25 becomes a score of 0.625.
- **Words:** `$search` on the `knowledge_text` index (English analyser; heading boosted ×2, as in memory; best 50).
- **Filters:** drafts and topic, on both indexes (`status` and `tags.topics` are indexed as filter and token fields).
- **Fusion:** reciprocal rank with k = 60, ties by id, exactly as in memory.
- **Indexes:** created at startup from `knowledge/atlas/knowledge_vector.json` and `knowledge_text.json` when missing (`KNOWLEDGE_ATLAS_MANAGE_INDEXES`, default true). An existing index is never changed: a new embedding model with another vector length means rebuilding `knowledge_vector` in Atlas and setting `KNOWLEDGE_ATLAS_DIMENSIONS`. The free M0 tier allows three search indexes; this uses two.
- **Fallback:** if Atlas can't search (an index still building or missing, or a database that isn't Atlas), the in-memory copy answers and a warning is logged.

It was checked on 2026-12-22 against an Atlas cluster (MongoDB Atlas, scratch database `scenesense_6d_check`, dropped afterwards):
- At startup the app created both indexes; they were queryable within about 20 seconds.
- The 42 evaluation searches all ran in Atlas, with no fallback. Recall@3 was **0.98 (41 of 42)**, the same as in memory, at about 0.75 s per search from India, query embedding included. The one miss differed: "How do aperture, shutter speed and ISO work together?" ranked the guide's ISO section first.
- The topic filter returned only that topic's guide. The drafts filter returned nothing when only reviewed guides were allowed, as expected while every guide is a draft.
- OpenAI usage: 44 embedding calls (one for the 76 passages, 43 queries), 5,813 tokens.

## Learn more and related reading

**Learn more (K9).** Each setting in a recommendation gets up to two guide sections (`LearnMoreLinker`). The choice is deterministic and uses no model:

- **Candidates:** only sections tagged with the setting.
- **Scoring:** a matching intent, the scene and each matching challenge score 4 each. A section in the setting's own guide gets 1 more; for example, aperture belongs to the Aperture guide and exposure compensation to Metering.
- **Leaving out:**
  - a section that scores nothing and isn't in the setting's own guide;
  - a genre guide (landscape, portrait, wildlife, night, macro) when the scene isn't one of its kinds, unless the section is tagged with the chosen intent.
- **Order:** score, then the order of the guides, at most one section per guide.
- **Hidden drafts:** when drafts are hidden, their sections aren't offered.

**Related reading.** `GET /knowledge/related` gives up to three sections for a scene and intent:

- **Query:** built from the scene category, its challenges and the intent, as words. The user's own description is never used.
- **Candidates:** what retrieval finds, plus every section tagged with the scene, the intent or a challenge, so a tagged section isn't missed when the words don't match.
- **Ranking:** by the number of matching tags, then retrieval order, one per guide.
- **Query embeddings** are cached by query text (500 entries), so the same kind of scene costs one embedding call.

## Ask SceneSense

`POST /knowledge/ask` answers a typed question from the guides (K8). The flow:

1. Check that the account is active, the question (3–300 characters), and that an answer provider is configured; otherwise 503 before anything else.
2. Count it against the user's own allowance (20 an hour), separate from search.
3. Retrieve up to five passages with the same hybrid retriever as search, drafts included only when they're shown. None → NOT_COVERED with no model call.
4. Send the passages and the question to `AnswerProvider` (OpenAI Responses API, strict schema; prompt in [AI-PROMPTS](AI-PROMPTS.md#ask-scenesense-knowledge-answers)).
5. Keep only paragraphs citing passages that were sent, number the citations in order and attach each section's guide, anchor, status and source. Nothing left → NOT_COVERED.
6. Record tokens, cost and outcome in `ai_usage` (`KNOWLEDGE_ANSWER`). The question is never stored, logged or cached: its embedding is computed per request, outside search's query cache.

The grounding is enforced in code, not left to the prompt: an answer can only show text that cites a passage SceneSense chose. The prompt also tells the model not to give settings for the user's own scene; settings come only from the photography engine. In keyword-only mode an unrelated question often still finds passages that share a word, so the model's NOT_COVERED is the main refusal there.

## Attribution

- Every passage carries its source.
- Search results and guides return the source's title, publisher, link and type.
- `GET /knowledge/sources/{id}` adds the licence and whether the text is stored.

## Still to come

- Manufacturer manual references ("In your camera's manual"): only two catalogue cameras cite a manual, and none with sections or pages. This needs verified page references first.
- Measured on 2026-12-20 with real embeddings (`text-embedding-3-small`; 76 passages in one call, 5,475 tokens): hybrid recall@3 on the 42 evaluation questions is **0.98 (41 of 42)**, against 0.90 with keywords only. The miss, "What shutter speed freezes a running dog?", returned the wildlife guide's shutter section instead of the expected one. CI still measures keyword recall only, since it can't call OpenAI.
