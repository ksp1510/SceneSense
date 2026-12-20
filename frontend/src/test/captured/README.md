# Captured API responses

Real responses from the backend (`photography-engine.v1`), captured on 2026-12-17 from a local API with test analyses and test equipment. Used by `features/recommendations/captured-responses.test.ts` to check that the web app's Zod schemas accept what the backend actually sends. Recapture them when the recommendation API changes.

| File                                    | Request                                                                                                         |
| --------------------------------------- | --------------------------------------------------------------------------------------------------------------- |
| `generic-no-meter.json`                 | Landscape, generic APS-C kit zoom, Balanced, no meter reading                                                   |
| `own-gear-meter.json`                   | Landscape, user-entered full-frame body and 24–70 mm f/2.8, Maximum sharpness, 35 mm, meter f/8 1/250 s ISO 100 |
| `bird-generic-no-meter.json`            | Bird in flight in dark overcast light, generic APS-C telephoto zoom, Balanced, no meter reading                 |
| `bird-generic-meter.json`               | The same with a meter reading of f/6.3 1/60 s ISO 800: warnings and alternatives                                |
| `intents.json`, `generic-profiles.json` | `GET /intents`, `GET /equipment/generic-profiles`                                                               |

Captured on 2026-12-18 from the API with the real catalogue and unverified entries shown (`CATALOGUE_SHOW_UNVERIFIED`), for `features/equipment/captured-responses.test.ts` and `e2e/equipment.spec.ts`:

| File                                           | Request                                                                                                                                                         |
| ---------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `manufacturers.json`                           | `GET /manufacturers`                                                                                                                                            |
| `cameras-canon.json`                           | `GET /cameras?manufacturer=CANON`                                                                                                                               |
| `lenses-for-r6-mark-ii.json`                   | `GET /lenses?cameraId=canon-eos-r6-mark-ii`                                                                                                                     |
| `camera-r6-mark-ii.json`, `lens-rf24-105.json` | `GET /cameras/canon-eos-r6-mark-ii`, `GET /lenses/canon-rf24-105mm-f4-7-1-is-stm`                                                                               |
| `equipment-list.json`                          | `GET /equipment` with two test kits: a catalogue body with a catalogue lens and a described lens, and a described camera and lens with optional values left out |
| `saved-kit-no-meter.json`                      | `POST /recommendations` for the first kit's first lens, Balanced, no meter reading                                                                              |

`equipment-list.json` and `saved-kit-no-meter.json` were captured again on 2026-12-18 after Phase 4 step 4, so the recommendation includes `manufacturerTerm` from the drafted (unverified) manufacturer names.

Captured on 2026-12-18 after Phase 7 step 7b from a local API with a test account and two test analyses (inserted directly, one with a 320 × 240 test-gradient thumbnail), for `features/history/captured-responses.test.ts` and `e2e/history.spec.ts`:

| File                        | Request                                                                                                    |
| --------------------------- | ---------------------------------------------------------------------------------------------------------- |
| `history-list.json`         | `GET /scene-analyses` after a note, one saved recommendation (generic APS-C kit zoom, Balanced) and a star |
| `analysis-detail.json`      | `GET /scene-analyses/{id}` for the analysis with the thumbnail                                             |
| `saved-recommendation.json` | `PUT /saved-recommendations/{id}/feedback` with Too dark and Too much noise and a comment                  |

Captured on 2026-12-20 after Phase 6 step 6c from a local API with the 15 draft guides, no OpenAI key (so search is keyword only), a test account and one test analysis (the landscape in `backend/src/test/resources/ai/valid-scene-facts.json`), for `features/learn/captured-responses.test.ts` and `e2e/learn.spec.ts`:

| File                             | Request                                                                                           |
| -------------------------------- | ------------------------------------------------------------------------------------------------- |
| `knowledge-topics.json`          | `GET /knowledge/topics`                                                                           |
| `knowledge-guide-aperture.json`  | `GET /knowledge/guides/aperture`                                                                  |
| `knowledge-search.json`          | `GET /knowledge/search?q=blurry background`                                                       |
| `knowledge-related.json`         | `GET /knowledge/related` for the test analysis, Balanced                                          |
| `recommendation-learn-more.json` | `POST /recommendations` for the test analysis, generic APS-C kit zoom, Balanced, with `learnMore` |

Captured on 2026-12-20 after Phase 6 step 6e from a local API with no OpenAI key, for `features/learn/captured-responses.test.ts` and `e2e/learn.spec.ts`. The component tests' `testAnswer` (`src/test/fixtures.ts`) is mock data.

| File                             | Request                                                  |
| -------------------------------- | -------------------------------------------------------- |
| `knowledge-ask-unavailable.json` | `POST /knowledge/ask` with no OpenAI key configured: 503 |

Captured on 2026-12-20 from a local API with the owner's OpenAI key (embeddings `text-embedding-3-small`, answers with the configured `OPENAI_MODEL`) and the 15 draft guides, for `features/learn/captured-responses.test.ts` and `e2e/learn.spec.ts`:

| File                             | Request                                                                       |
| -------------------------------- | ----------------------------------------------------------------------------- |
| `knowledge-ask-answer.json`      | `POST /knowledge/ask` "How do I blur the background in a portrait?"           |
| `knowledge-ask-not-covered.json` | `POST /knowledge/ask` "What's the best camera to buy for under 1000 dollars?" |
