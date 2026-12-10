# ADR-0003: RFC 9457 problem details as the single error format

**Status:** Accepted, 2026-12-10 · **Decision D6** in the Phase 1 plan

## Context

The TDD's error example has `timestamp`, `status`, `code`, `message` and `details`. Spring 7 supports RFC 9457 `ProblemDetail` natively. Errors come from three places: controllers, Spring MVC itself, and servlet filters or Spring Security, which run before MVC.

## Decision

- Every error is an RFC 9457 problem detail (`application/problem+json`), extended with the TDD's `code`, `timestamp` and `details`, plus `traceId`. The TDD's `message` maps to the standard `detail` member.
- **Codes:** they come from one enum, `ErrorCode`, which fixes each code's HTTP status and title. Clients branch on `code` only.
- **MVC errors:** handled by `GlobalExceptionHandler`, which extends `ResponseEntityExceptionHandler`. Framework errors are enriched rather than replaced.
- **Filter and security errors:** written by `ProblemDetailWriter` as an explicitly ordered map, so the JSON shape does not depend on Jackson mix-in registration.
- **500 responses:** they carry a generic `detail`. The exception is logged with the trace id instead.

## Consequences

- One parser on the client (`parseErrorResponse`).
- Adding a code means adding it to `ErrorCode`, the frontend `ErrorCode` type and the [API specification](../API-SPECIFICATION.md#error-codes).
