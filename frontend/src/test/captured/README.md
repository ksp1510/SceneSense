# Captured API responses

Real responses from the backend (`photography-engine.v1`), captured on 2026-12-17 from a local API with test analyses and test equipment. Used by `features/recommendations/captured-responses.test.ts` to check that the web app's Zod schemas accept what the backend actually sends. Recapture them when the recommendation API changes.

| File                                    | Request                                                                                                         |
| --------------------------------------- | --------------------------------------------------------------------------------------------------------------- |
| `generic-no-meter.json`                 | Landscape, generic APS-C kit zoom, Balanced, no meter reading                                                   |
| `own-gear-meter.json`                   | Landscape, user-entered full-frame body and 24–70 mm f/2.8, Maximum sharpness, 35 mm, meter f/8 1/250 s ISO 100 |
| `bird-generic-no-meter.json`            | Bird in flight in dark overcast light, generic APS-C telephoto zoom, Balanced, no meter reading                 |
| `bird-generic-meter.json`               | The same with a meter reading of f/6.3 1/60 s ISO 800: warnings and alternatives                                |
| `intents.json`, `generic-profiles.json` | `GET /intents`, `GET /equipment/generic-profiles`                                                               |
