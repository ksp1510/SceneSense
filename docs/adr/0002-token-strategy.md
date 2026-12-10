# ADR-0002: Browser token strategy and single-origin topology

**Status:** Accepted, 2026-12-10 · **Decisions D3, D4, D5** in the Phase 1 plan

## Context

The PWA needs authenticated API calls. The options were: tokens in localStorage (readable by any XSS), a server-side session, or short-lived tokens in memory plus a refresh mechanism. The frontend and API are separate processes.

## Decision

1. **Access token:** an ES256 JWT, 15 minutes, held in JavaScript memory only. It is sent as `Authorization: Bearer`. It is issued and verified with Spring Security's OAuth2 Resource Server and Nimbus; there is no third-party JWT library.
2. **Refresh token:**
   - 256 random bits in an httpOnly, `Secure` (except on local http), `SameSite=Strict` cookie, scoped to `Path=/api/v1/auth`, valid for 14 days.
   - Stored server-side only as SHA-256.
   - Rotated on every use, in a family that starts at login.
   - Presenting an already-rotated token revokes the family (reuse detection).
3. **One origin:** the browser reaches the API at `/api/*` on the web app's origin. Next.js rewrites do this locally; CloudFront path routing does it in AWS. No CORS, and the cookie is first-party.
4. **CSRF:** only `/auth/refresh` and `/auth/logout` are authenticated by cookie, and `SameSite=Strict` keeps the cookie off cross-site requests. Bearer-token endpoints are not CSRF-exposed.
5. **Keys:** ES256 keys come from `JWT_PRIVATE_KEY` / `JWT_PUBLIC_KEY` (AWS Secrets Manager in AWS). Locally, an ephemeral key pair is allowed with a warning. `prod` refuses to start without real keys.
6. **Multiple tabs:** browser tabs share the cookie, so two tabs refreshing at once would present the same token twice and trigger reuse detection. The client serialises refreshes across tabs with the Web Locks API, and shares one in-flight refresh within a tab.

## Consequences

- **XSS:** XSS can still act as the user while the page is open, but cannot steal a long-lived credential.
- **Page reloads:** each reload costs one refresh request.
- **Disabled accounts:** they lose API access immediately, because `/users/me` and refresh check the account. Other endpoints added later must also load the user or accept up to 15 minutes of access.
- **Session lifetime:** with no absolute family lifetime, an active session never expires. A cap must be decided before production.
- **Old browsers:** without Web Locks support (very old browsers), two tabs refreshing at the same moment can sign the user out. This is rare and recoverable by signing in again.
