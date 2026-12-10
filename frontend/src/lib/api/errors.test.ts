import { describe, expect, it } from "vitest";
import { parseErrorResponse } from "./errors";

describe("parseErrorResponse", () => {
  it("reads a problem detail, including field errors and trace id", async () => {
    const response = new Response(
      JSON.stringify({
        type: "https://scenesense.app/problems/validation-failed",
        title: "Validation failed",
        status: 400,
        detail: "The request contains invalid fields.",
        code: "VALIDATION_FAILED",
        timestamp: "2026-12-10T10:00:00Z",
        details: [{ field: "email", message: "Enter a valid email address." }],
        traceId: "abc-123",
      }),
      { status: 400, headers: { "Content-Type": "application/problem+json" } },
    );
    const error = await parseErrorResponse(response);
    expect(error.status).toBe(400);
    expect(error.code).toBe("VALIDATION_FAILED");
    expect(error.message).toBe("The request contains invalid fields.");
    expect(error.fieldErrors).toEqual([
      { field: "email", message: "Enter a valid email address." },
    ]);
    expect(error.traceId).toBe("abc-123");
  });

  it("reads Retry-After for rate limiting", async () => {
    const response = new Response(
      JSON.stringify({
        status: 429,
        code: "RATE_LIMITED",
        detail: "Too many attempts.",
        details: [],
      }),
      { status: 429, headers: { "Retry-After": "42" } },
    );
    const error = await parseErrorResponse(response);
    expect(error.code).toBe("RATE_LIMITED");
    expect(error.retryAfterSeconds).toBe(42);
  });

  it("treats a non-JSON 502 from a proxy as the service being unavailable", async () => {
    const error = await parseErrorResponse(
      new Response("<html>Bad gateway</html>", { status: 502 }),
    );
    expect(error.code).toBe("SERVICE_UNAVAILABLE");
    expect(error.isUnavailable).toBe(true);
  });

  it("does not trust a JSON body that is not a problem detail", async () => {
    const error = await parseErrorResponse(
      new Response(JSON.stringify({ oops: true }), { status: 400 }),
    );
    expect(error.code).toBe("UNEXPECTED_RESPONSE");
  });
});
