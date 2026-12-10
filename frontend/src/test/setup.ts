import "@testing-library/jest-dom/vitest";
import { cleanup } from "@testing-library/react";
import { afterAll, afterEach, beforeAll } from "vitest";
import { setAccessToken } from "@/lib/api/token-store";
import { server } from "./msw-server";

// jsdom has no origin-relative fetch; resolve /api/* against a fixed test origin.
const TEST_ORIGIN = "http://localhost:3000";
const realFetch = globalThis.fetch;
globalThis.fetch = (input: RequestInfo | URL, init?: RequestInit) =>
  realFetch(
    typeof input === "string" && input.startsWith("/") ? `${TEST_ORIGIN}${input}` : input,
    init,
  );

beforeAll(() => server.listen({ onUnhandledFrame: "error" }));
afterEach(() => {
  server.resetHandlers();
  cleanup();
  setAccessToken(null);
});
afterAll(() => server.close());
