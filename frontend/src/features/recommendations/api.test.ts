import { http, HttpResponse } from "msw";
import { describe, expect, it } from "vitest";
import { setAccessToken } from "@/lib/api/token-store";
import { testIntents, testRecommendation } from "@/test/fixtures";
import { server } from "@/test/msw-server";
import { createRecommendation, getIntents } from "./api";

describe("createRecommendation", () => {
  it("posts the request as JSON with the access token", async () => {
    let body: unknown;
    let authorization: string | null = null;
    server.use(
      http.post("*/api/v1/recommendations", async ({ request }) => {
        body = await request.json();
        authorization = request.headers.get("Authorization");
        return HttpResponse.json(testRecommendation);
      }),
    );
    setAccessToken("token-1");

    const result = await createRecommendation({
      sceneAnalysisId: "analysis-1",
      equipment: { genericProfileId: "aps-c-kit-zoom" },
      intent: "BALANCED",
      meterReading: { aperture: 8, shutterSeconds: 0.004, iso: 100 },
    });

    expect(authorization).toBe("Bearer token-1");
    expect(body).toEqual({
      sceneAnalysisId: "analysis-1",
      equipment: { genericProfileId: "aps-c-kit-zoom" },
      intent: "BALANCED",
      meterReading: { aperture: 8, shutterSeconds: 0.004, iso: 100 },
    });
    expect(result.settings[1]?.status).toBe("REQUIRES_METERING");
  });

  it("rejects a response that doesn't match the schema", async () => {
    server.use(
      http.post("*/api/v1/recommendations", () =>
        HttpResponse.json({ ...testRecommendation, settings: [{ setting: "NOPE" }] }),
      ),
    );
    await expect(
      createRecommendation({
        sceneAnalysisId: "analysis-1",
        equipment: { genericProfileId: "aps-c-kit-zoom" },
      }),
    ).rejects.toThrow();
  });
});

it("loads the configured intents", async () => {
  server.use(http.get("*/api/v1/intents", () => HttpResponse.json(testIntents)));
  await expect(getIntents()).resolves.toEqual(testIntents);
});
