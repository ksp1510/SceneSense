# ADR-0007: Call the OpenAI Responses API with Spring's RestClient

**Status:** Accepted (2026-12-16, Phase 3). Resolves roadmap decision 4.

## Context

Scene analysis calls the OpenAI Responses API with an image, a prompt and a strict JSON Schema (Structured Outputs). Three options were open:

- the official OpenAI Java SDK;
- Spring AI;
- Spring's own HTTP client. PROJECT-INSTRUCTIONS lists WebClient; TDD §2 lists WebClient and mentions Spring AI and the SDK.

The API is a servlet (Spring MVC) application on Java 21 with virtual threads enabled. One call per analysis is made, synchronously, inside the user's request.

## Decision

Use Spring's **RestClient** on the JDK `HttpClient` (`OpenAiResponsesClient`), not WebClient, the SDK or Spring AI.

- **RestClient rather than WebClient.** WebClient is reactive and would pull in Reactor and `spring-webflux` to make one blocking call from a servlet thread. With virtual threads, a blocking RestClient call costs no platform thread while it waits. RestClient is the synchronous counterpart Spring recommends for MVC applications. The project instruction's intent, Spring's HTTP stack rather than an extra client, is kept.
- **No SDK or Spring AI.** The request is small: one `POST /v1/responses` with a JSON body. Writing it directly keeps the exact Structured Outputs payload visible and testable (`OpenAiSceneAnalysisProviderTest`), avoids a large dependency that changes often, and leaves retries, timeouts and error mapping under our control.
- **Behind an interface.** `SceneAnalysisProvider` keeps the rest of the system independent of OpenAI. Moving to the SDK later changes only `com.scenesense.ai`.

## Consequences

- Retries, back-off, `Retry-After` handling and OpenAI's error format are our code. They are covered by `OpenAiResponsesClientTest` against a real local HTTP server.
- New Responses API features need hand-written request fields rather than an SDK upgrade.
- A read timeout is not retried. Each attempt has its own timeout, though, and a slow 429 or 5xx can be retried, so the worst-case wait is about (`OPENAI_MAX_RETRIES` + 1) × `OPENAI_TIMEOUT` plus pauses. An overall deadline can be added if that proves too long.
