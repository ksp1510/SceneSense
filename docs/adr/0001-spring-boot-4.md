# ADR-0001: Spring Boot 4.1 instead of 3.x

**Status:** Accepted, 2026-12-10 · **Decision D1** in the Phase 1 plan

## Context

The TDD specifies Spring Boot 3.x, and adds: "Use the currently supported Spring Boot release compatible with the selected Java runtime when implementation begins." Open-source support for the last 3.x line (3.5) ended on 2026-06-30, and 4.0's ends in 2026-12.

## Decision

Use Spring Boot **4.1.x** (4.1.3 at the time of writing) on Java 21. 4.2.0 was also available. 4.1 was approved and is supported until 2027-07, so the upgrade to 4.2 is planned rather than taken mid-phase.

## Consequences

- **Spring Framework 7, Spring Security 7, Jackson 3.** Jackson 3 uses the `tools.jackson.*` packages. Jackson annotations remain in `com.fasterxml.jackson.annotation`.
- **Modular starters and test modules.** For example `spring-boot-starter-webmvc` and `spring-boot-starter-security-oauth2-resource-server`, with matching `*-test` starters. Test annotations moved, for example `org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc`.
- **MongoDB connection properties** are `spring.mongodb.*`.
- **Upgrade to 4.2** before 4.1 support ends.
