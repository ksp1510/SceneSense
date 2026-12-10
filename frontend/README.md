# SceneSense web app

Next.js 16 frontend. See the [root README](../README.md) for running the whole stack and [docs/ARCHITECTURE.md](../docs/ARCHITECTURE.md#4-frontend) for the structure.

```bash
npm install
API_PROXY_TARGET=http://localhost:8080 npm run dev   # http://localhost:3000
npm test             # Vitest + Testing Library + MSW
npm run build && npm run e2e   # Playwright (PLAYWRIGHT_CHANNEL=chrome to use installed Chrome)
npm run lint && npm run typecheck && npm run format:check
```

- **Routes and logic:** routes live in `src/app`; feature logic lives in `src/features/*`.
- **Business logic:** never in page components (PROJECT-INSTRUCTIONS §10).
- **API access:** all calls go through `src/lib/api/client.ts`.
- **Configuration:** only `NEXT_PUBLIC_*` variables reach the browser, validated in `src/lib/env.ts`. Never put secrets in them.
- **`AGENTS.md`:** written by Next.js tooling; keep it.
