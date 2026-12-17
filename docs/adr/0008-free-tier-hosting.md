# ADR-0008: Host the first deployment on Vercel, Render and MongoDB Atlas free plans

**Status:** Accepted (2026-12-17, Phase 1b). Supersedes the AWS plan for the first deployment; AWS (PROJECT-INSTRUCTIONS §2) remains the target for production.

## Context

The project owner wants the first public deployment to cost nothing. PROJECT-INSTRUCTIONS §2 and the roadmap's Phase 1b plan AWS:
- ECS and an ALB for the API;
- CloudFront in front of both apps;
- Secrets Manager.

That needs an AWS account and doesn't fit a free budget.

The app was built for hosting behind a reverse proxy:
- the browser calls `/api/*` on its own origin;
- the refresh-token cookie is first-party;
- no CORS is needed (ADR-0002).

Every free option has to keep that shape.

## Decision

| Part | Service | Plan |
|---|---|---|
| Web app | Vercel | Hobby (free; Vercel's terms limit it to non-commercial use) |
| API | Render, Docker web service from `backend/Dockerfile` (`render.yaml`), Singapore region | Free: 0.1 CPU, 512 MB, sleeps after 15 minutes idle |
| Database | MongoDB Atlas | M0 (free) |

- **Same-origin API.** Vercel forwards `/api/*` to Render (`frontend/vercel.json`). The browser still talks only to the Vercel domain, so ADR-0002 holds unchanged.
- **Only Vercel can reach `/api`.** Vercel adds a shared secret header to forwarded requests (`x-scenesense-proxy-secret`, from `ORIGIN_SECRET`). Vercel's `set` transform replaces any value a visitor sends. The API's `TrustedProxyFilter` refuses `/api` requests without it (403). The health endpoints stay open for Render.
- **Real client addresses.** Without a fix, every request would appear to come from Vercel, so all users would share one set of per-IP rate limits. When the secret matches, the API reads the visitor's address from `x-real-ip`, which Vercel sets on forwarded requests. The header is configurable (`PROXY_CLIENT_IP_HEADER`).
- **Timeouts.** Vercel gives a forwarded request 120 s to start answering, and that limit can't be configured. `OPENAI_TIMEOUT=30s` with 2 retries bounds the worst case at about 110 s (3 × 30 s plus at most 2 × 10 s of back-off). A typical analysis takes 10–20 s.
- **Memory.** JVM flags in `JAVA_TOOL_OPTIONS` fit the 512 MB instance. Measured with the production profile and a simulated 512 MB limit: about 225 MB after startup, under 300 MB after 80 sign-ups and logins.
- **Secrets.** Secrets are Render and Vercel environment variables instead of AWS Secrets Manager. None are committed.

## Consequences

- **Cold starts.** After 15 idle minutes, the first request waits for the API to start.
  - Startup took 6.5 s on a development machine; on 0.1 CPU it is unmeasured and may take far longer.
  - If startup takes more than Vercel's 120 s, that first request gets a 504, and reloading works.
- **Timeouts.** With 30 s per attempt, one OpenAI answer slower than 30 s fails, because read timeouts aren't retried (ADR-0007). `OPENAI_TIMEOUT=45s` with 1 retry is the alternative, at about 100 s in the worst case.
- **Rate limits reset** when the instance sleeps or redeploys, because the counts are kept in memory. That's acceptable for one instance (roadmap decision 7 still applies before scaling out).
- **The Render URL is in `vercel.json`.** `vercel.json` can't read the destination from an environment variable.
  - The committed value is a placeholder that can never resolve (`*.invalid`), so nothing is forwarded until the owner enters their own service's URL.
  - A guessed `onrender.com` name could belong to someone else, and Vercel would send them passwords and the secret.
- **Verify the secret header and client IP after the first deploy** (docs/DEPLOYMENT.md §5). The secret-header route and the forwarded IP headers follow Vercel's documentation, but Vercel publishes no way to test them before deploying.
- **Moving to AWS later** changes only infrastructure:
  - CloudFront takes over `/api` routing;
  - `PROXY_SHARED_SECRET` is left empty, which disables the filter;
  - secrets move to Secrets Manager.

  No application code depends on Render or Vercel.
- **OpenAI usage is billed** to the owner's key. It's the one cost that isn't free.
