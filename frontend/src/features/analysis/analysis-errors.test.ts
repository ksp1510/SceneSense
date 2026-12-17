import { describe, expect, it } from "vitest";
import { ApiError, networkError, type ErrorCode } from "@/lib/api/errors";
import { describeAnalysisFailure, formatWait } from "./analysis-errors";

function apiError(
  code: ErrorCode,
  status: number,
  extra: Partial<ConstructorParameters<typeof ApiError>[0]> = {},
) {
  return new ApiError({ code, status, message: `Server says ${code}`, ...extra });
}

describe("describeAnalysisFailure", () => {
  it("offers only a retake when the model refused the frame", () => {
    const failure = describeAnalysisFailure(apiError("ANALYSIS_REFUSED", 422));
    expect(failure.canRetry).toBe(false);
    expect(failure.message).toBe("Server says ANALYSIS_REFUSED");
  });

  it.each([
    ["ANALYSIS_FAILED", 502],
    ["ANALYSIS_TIMEOUT", 504],
    ["ANALYSIS_UNAVAILABLE", 503],
  ] as const)("offers a retry for %s and shows the server's message", (code, status) => {
    const failure = describeAnalysisFailure(apiError(code, status));
    expect(failure.canRetry).toBe(true);
    expect(failure.message).toBe(`Server says ${code}`);
  });

  it("passes on how long to wait", () => {
    const failure = describeAnalysisFailure(
      apiError("ANALYSIS_UNAVAILABLE", 503, { retryAfterSeconds: 30 }),
    );
    expect(failure.retryAfterSeconds).toBe(30);
    const limited = describeAnalysisFailure(
      apiError("RATE_LIMITED", 429, { retryAfterSeconds: 1800 }),
    );
    expect(limited.title).toBe("Analysis limit reached");
    expect(limited.retryAfterSeconds).toBe(1800);
  });

  it("shows the field message for an image the server won't accept", () => {
    const failure = describeAnalysisFailure(
      apiError("VALIDATION_FAILED", 400, {
        fieldErrors: [{ field: "image", message: "The image is too small." }],
      }),
    );
    expect(failure.canRetry).toBe(false);
    expect(failure.message).toBe("The image is too small.");
  });

  it("offers a retry when offline or for an unexpected server error", () => {
    expect(describeAnalysisFailure(networkError()).canRetry).toBe(true);
    expect(describeAnalysisFailure(apiError("INTERNAL_ERROR", 500)).canRetry).toBe(true);
    expect(describeAnalysisFailure(new Error("boom")).canRetry).toBe(true);
  });
});

describe("formatWait", () => {
  it.each([
    [30, "30 seconds"],
    [120, "2 minutes"],
    [3600, "1 hour"],
    [7200, "2 hours"],
  ])("%i s → %s", (seconds, text) => {
    expect(formatWait(seconds)).toBe(text);
  });
});
