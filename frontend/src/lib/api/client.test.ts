import { http, HttpResponse } from "msw";
import { describe, expect, it, vi } from "vitest";
import { z } from "zod";
import "@/features/auth/session";
import { authResponse, problem } from "@/test/fixtures";
import { server } from "@/test/msw-server";
import { apiRequest } from "./client";
import { getAccessToken, onSessionEnded, setAccessToken } from "./token-store";

const okSchema = z.object({ ok: z.literal(true) });

describe("apiRequest", () => {
  it("returns an image as a Blob, refreshing an expired token first", async () => {
    setAccessToken("expired");
    server.use(
      http.post("*/api/v1/auth/refresh", () => HttpResponse.json(authResponse("fresh"))),
      http.get("*/api/v1/picture", ({ request }) =>
        request.headers.get("Authorization") === "Bearer fresh"
          ? HttpResponse.arrayBuffer(new Uint8Array([1, 2, 3]).buffer, {
              headers: { "Content-Type": "image/jpeg" },
            })
          : problem(401, "TOKEN_EXPIRED", "Expired"),
      ),
    );
    const blob = await apiRequest<Blob>("/picture", { blob: true });
    expect(blob.size).toBe(3);
    expect(blob.type).toBe("image/jpeg");
  });

  it("sends the access token as a bearer token", async () => {
    setAccessToken("token-a");
    server.use(
      http.get("*/api/v1/thing", ({ request }) =>
        HttpResponse.json({ ok: request.headers.get("Authorization") === "Bearer token-a" }),
      ),
    );
    await expect(apiRequest("/thing", { schema: z.object({ ok: z.boolean() }) })).resolves.toEqual({
      ok: true,
    });
  });

  it("refreshes once for concurrent expired requests, then retries each", async () => {
    setAccessToken("expired");
    let refreshCalls = 0;
    server.use(
      http.post("*/api/v1/auth/refresh", async () => {
        refreshCalls += 1;
        await new Promise((r) => setTimeout(r, 20));
        return HttpResponse.json(authResponse("fresh"));
      }),
      http.get("*/api/v1/thing", ({ request }) =>
        request.headers.get("Authorization") === "Bearer fresh"
          ? HttpResponse.json({ ok: true })
          : problem(401, "TOKEN_EXPIRED", "The access token has expired."),
      ),
    );

    const results = await Promise.all([
      apiRequest("/thing", { schema: okSchema }),
      apiRequest("/thing", { schema: okSchema }),
      apiRequest("/thing", { schema: okSchema }),
    ]);

    expect(results).toEqual([{ ok: true }, { ok: true }, { ok: true }]);
    expect(refreshCalls).toBe(1);
    expect(getAccessToken()).toBe("fresh");
  });

  it("ends the session when the refresh is rejected", async () => {
    setAccessToken("expired");
    const ended = vi.fn();
    const unsubscribe = onSessionEnded(ended);
    server.use(
      http.post("*/api/v1/auth/refresh", () => problem(401, "TOKEN_INVALID", "Sign in again.")),
      http.get("*/api/v1/thing", () =>
        problem(401, "TOKEN_EXPIRED", "The access token has expired."),
      ),
    );

    await expect(apiRequest("/thing", { schema: okSchema })).rejects.toMatchObject({
      code: "TOKEN_EXPIRED",
    });
    expect(ended).toHaveBeenCalledTimes(1);
    expect(getAccessToken()).toBeNull();
    unsubscribe();
  });

  it("does not refresh for errors other than an expired token", async () => {
    setAccessToken("bad");
    const refresh = vi.fn();
    server.use(
      http.post("*/api/v1/auth/refresh", () => {
        refresh();
        return HttpResponse.json(authResponse());
      }),
      http.get("*/api/v1/thing", () => problem(403, "ACCESS_DENIED", "No.")),
    );
    await expect(apiRequest("/thing")).rejects.toMatchObject({
      status: 403,
      code: "ACCESS_DENIED",
    });
    expect(refresh).not.toHaveBeenCalled();
  });

  it("reports an unreachable server as a network error", async () => {
    server.use(http.get("*/api/v1/thing", () => HttpResponse.error()));
    await expect(apiRequest("/thing")).rejects.toMatchObject({ code: "NETWORK_ERROR", status: 0 });
  });

  it("rejects a success response that does not match the schema", async () => {
    server.use(http.get("*/api/v1/thing", () => HttpResponse.json({ unexpected: 1 })));
    await expect(apiRequest("/thing", { schema: okSchema })).rejects.toMatchObject({
      code: "UNEXPECTED_RESPONSE",
    });
  });
});
