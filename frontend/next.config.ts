import type { NextConfig } from "next";

/**
 * The browser always calls the API on the same origin (/api/*), so the refresh cookie stays
 * first-party and no CORS is needed (ADR-0002). Locally, Next.js forwards /api/* to the Spring
 * Boot API. In AWS, CloudFront routes /api/* to the API load balancer and API_PROXY_TARGET is
 * left unset. The rewrite is fixed at build time for `next build`.
 */
const apiProxyTarget = process.env.API_PROXY_TARGET?.replace(/\/$/, "");

const securityHeaders = [
  { key: "X-Content-Type-Options", value: "nosniff" },
  { key: "X-Frame-Options", value: "DENY" },
  { key: "Referrer-Policy", value: "strict-origin-when-cross-origin" },
  // The camera is needed from Phase 2, on this origin only.
  { key: "Permissions-Policy", value: "camera=(self), microphone=(), geolocation=()" },
];

const nextConfig: NextConfig = {
  output: "standalone",
  poweredByHeader: false,
  experimental: {
    // The local /api rewrite gives up after 30 s by default. A scene analysis is usually done in
    // 10–20 s, but the API allows up to 3 OpenAI attempts of 60 s each (docs/AI-PROMPTS.md).
    // In AWS this rewrite is off; CloudFront and the load balancer timeouts need the same
    // headroom (Phase 1b).
    proxyTimeout: 200_000,
  },
  cacheComponents: true,
  partialPrefetching: true,
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
  async headers() {
    return [{ source: "/:path*", headers: securityHeaders }];
  },
  async rewrites() {
    if (!apiProxyTarget) {
      return [];
    }
    return [{ source: "/api/:path*", destination: `${apiProxyTarget}/api/:path*` }];
  },
};

export default nextConfig;
