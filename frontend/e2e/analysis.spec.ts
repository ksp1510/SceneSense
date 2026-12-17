import { expect, test, type Page, type Request } from "@playwright/test";
import genericProfiles from "../src/test/captured/generic-profiles.json";
import recommendation from "../src/test/captured/generic-no-meter.json";
import meteredRecommendation from "../src/test/captured/own-gear-meter.json";
import intents from "../src/test/captured/intents.json";
import { liveTrackCount, mockSignedIn, trackStreams } from "./support/session";

/** Mock data for end-to-end tests only: a scene analysis as the API returns it. */
const analysis = {
  id: "e2e-analysis",
  createdAt: "2026-12-17T12:00:00Z",
  schemaVersion: "scene-facts.v1",
  additionalContext: "Test pattern on a screen",
  image: { width: 1280, height: 720 },
  facts: {
    imageQuality: { usable: true, issues: [] },
    sceneCategory: "STILL_LIFE",
    sceneCategoryConfidence: "MEDIUM",
    environment: "INDOOR",
    primarySubject: {
      description: "A coloured test pattern",
      kind: "OBJECT",
      approximateDistance: "CLOSE",
      confidence: "HIGH",
    },
    secondarySubjects: [],
    lighting: {
      source: "INDOOR_ARTIFICIAL",
      quality: "SOFT",
      direction: "FRONT",
      apparentBrightness: "BRIGHT",
      contrast: "MEDIUM",
      confidence: "LOW",
    },
    movement: { primarySubject: "STATIONARY", description: null, confidence: "HIGH" },
    challenges: [],
    compositionSuggestions: ["Fill the frame with the pattern"],
    observations: ["Vertical colour bars"],
    assumptions: ["The pattern is displayed on a screen"],
    uncertainties: ["The light source can't be identified"],
  },
};

async function captureFrame(page: Page) {
  await page.goto("/analyze");
  await page.getByRole("button", { name: "Start camera" }).click();
  const camera = page.getByRole("dialog", { name: "Camera" });
  const video = camera.getByLabel("Live camera preview");
  await expect
    .poll(() => video.evaluate((v: HTMLVideoElement) => v.readyState >= 2 && v.videoWidth > 0))
    .toBe(true);
  await camera.getByRole("button", { name: "Capture frame" }).click();
  await expect(page.getByRole("heading", { name: "Captured frame" })).toBeVisible();
}

test.beforeEach(async ({ page }) => {
  await mockSignedIn(page);
});

test("analyses a captured frame and shows the scene", async ({ page }) => {
  await trackStreams(page);
  const uploads: Request[] = [];
  // Registered after mockSignedIn, so it takes precedence for this endpoint.
  await page.route("**/api/v1/scene-analyses", async (route) => {
    uploads.push(route.request());
    await route.fulfill({ status: 201, json: analysis });
  });

  await captureFrame(page);
  expect(uploads).toHaveLength(0);

  await page.getByLabel("Describe the scene (optional)").fill("Test pattern on a screen");
  await page.getByRole("button", { name: "Analyze scene" }).click();

  await expect(page.getByRole("heading", { name: "Scene analysis" })).toBeFocused();
  await expect(page.getByText("Still life")).toBeVisible();
  await expect(page.getByText("A coloured test pattern")).toBeVisible();
  await expect(page.getByRole("heading", { name: "Camera settings" })).toBeVisible();
  await expect(page.getByText("Not available yet")).toHaveCount(0);
  expect(await liveTrackCount(page)).toBe(0);

  // One multipart upload: the real JPEG from the canvas, the description, and the token.
  expect(uploads).toHaveLength(1);
  const request = uploads[0];
  expect(request.method()).toBe("POST");
  expect(await request.headerValue("authorization")).toBe("Bearer e2e-token");
  const contentType = (await request.headerValue("content-type")) ?? "";
  expect(contentType).toMatch(/^multipart\/form-data; boundary=/);
  const body = request.postDataBuffer() ?? Buffer.alloc(0);
  const text = body.toString("latin1");
  expect(text).toContain('name="image"; filename="frame.jpg"');
  expect(text).toContain("Content-Type: image/jpeg");
  expect(text).toContain('name="additionalContext"');
  expect(text).toContain("Test pattern on a screen");
  // The image part starts with the JPEG signature.
  const imageStart = body.indexOf("\r\n\r\n", body.indexOf('name="image"')) + 4;
  expect([...body.subarray(imageStart, imageStart + 3)]).toEqual([0xff, 0xd8, 0xff]);

  await page.getByRole("button", { name: "Done" }).click();
  await expect(page.getByRole("heading", { name: "Scene Analyzer" })).toBeVisible();
});

test("recommends camera settings, then exact ones from the meter reading", async ({ page }) => {
  // Real API responses captured from the backend (src/test/captured/README.md).
  const requests: Record<string, unknown>[] = [];
  await page.route("**/api/v1/scene-analyses", (route) =>
    route.fulfill({ status: 201, json: analysis }),
  );
  await page.route("**/api/v1/intents", (route) => route.fulfill({ json: intents }));
  await page.route("**/api/v1/equipment/generic-profiles", (route) =>
    route.fulfill({ json: genericProfiles }),
  );
  await page.route("**/api/v1/recommendations", async (route) => {
    const body = route.request().postDataJSON() as Record<string, unknown>;
    requests.push(body);
    await route.fulfill({ json: body.meterReading ? meteredRecommendation : recommendation });
  });

  await captureFrame(page);
  await page.getByRole("button", { name: "Analyze scene" }).click();
  await expect(page.getByRole("heading", { name: "Scene analysis" })).toBeFocused();

  await page.getByLabel("Your equipment").selectOption("aps-c-kit-zoom");
  await expect(page.getByRole("radio", { name: /Balanced/ })).toBeChecked();
  await page.getByRole("button", { name: "Get camera settings" }).click();

  const shutter = page.getByRole("article", { name: "Shutter speed" });
  await expect(shutter.getByText("Needs your meter reading")).toBeVisible();
  await expect(
    page.getByRole("article", { name: "Aperture" }).getByText("Generic profile"),
  ).toBeVisible();
  expect(requests[0]).toEqual({
    sceneAnalysisId: "e2e-analysis",
    equipment: { genericProfileId: "aps-c-kit-zoom" },
    intent: "BALANCED",
  });

  await page.getByRole("combobox", { name: "Aperture" }).selectOption("8");
  await page.getByRole("combobox", { name: "Shutter speed" }).selectOption({ label: "1/250 s" });
  await page.getByRole("combobox", { name: "ISO" }).selectOption("100");
  await page.getByRole("button", { name: "Calculate exact settings" }).click();

  await expect(shutter.getByText("1/250 s")).toBeVisible();
  await expect(page.getByText(/Calculated from your meter reading/)).toBeVisible();
  expect(requests[1]?.meterReading).toEqual({ aperture: 8, shutterSeconds: 0.004, iso: 100 });
});

test("explains a failed analysis and keeps the frame for a retry", async ({ page }) => {
  let calls = 0;
  await page.route("**/api/v1/scene-analyses", async (route) => {
    calls += 1;
    if (calls === 1) {
      await route.fulfill({
        status: 503,
        contentType: "application/problem+json",
        headers: { "Retry-After": "30" },
        json: {
          status: 503,
          title: "Analysis unavailable",
          code: "ANALYSIS_UNAVAILABLE",
          detail: "The analysis service is busy or unavailable. Try again shortly.",
          details: [],
          traceId: "e2e-trace",
        },
      });
      return;
    }
    await route.fulfill({ status: 201, json: analysis });
  });

  await captureFrame(page);
  await page.getByRole("button", { name: "Analyze scene" }).click();

  // Next.js adds its own role="alert" route announcer, so pick ours by content.
  const alert = page.getByRole("alert").filter({ hasText: "Analysis unavailable" });
  await expect(alert).toBeVisible();
  await expect(alert).toContainText("Try again in about 30 seconds.");
  await expect(page.getByRole("img", { name: "The frame you captured" })).toBeVisible();

  await alert.getByRole("button", { name: "Try again" }).click();
  await expect(page.getByRole("heading", { name: "Scene analysis" })).toBeVisible();
  expect(calls).toBe(2);
});
