import { expect, test, type Page, type Request } from "@playwright/test";
import detail from "../src/test/captured/analysis-detail.json";
import list from "../src/test/captured/history-list.json";
import savedRecommendation from "../src/test/captured/saved-recommendation.json";
import genericProfiles from "../src/test/captured/generic-profiles.json";
import intents from "../src/test/captured/intents.json";
import { analysis } from "./support/analysis";
import { mockSignedIn } from "./support/session";

test.beforeEach(async ({ page }) => {
  await mockSignedIn(page);
  await page.route("**/api/v1/intents", (route) => route.fulfill({ json: intents }));
  await page.route("**/api/v1/equipment/generic-profiles", (route) =>
    route.fulfill({ json: genericProfiles }),
  );
  await page.route("**/api/v1/equipment", (route) => route.fulfill({ json: [] }));
});

async function captureFrame(page: Page) {
  await page.goto("/analyze");
  await page.getByRole("button", { name: "Start camera" }).click();
  await captureWhenLive(page);
}

/** Waits for the camera to deliver a frame, then captures it. */
async function captureWhenLive(page: Page) {
  const camera = page.getByRole("dialog", { name: "Camera" });
  const video = camera.getByLabel("Live camera preview");
  await expect
    .poll(() => video.evaluate((v: HTMLVideoElement) => v.readyState >= 2 && v.videoWidth > 0))
    .toBe(true);
  await camera.getByRole("button", { name: "Capture frame" }).click();
  await expect(page.getByRole("heading", { name: "Captured frame" })).toBeVisible();
}

/** The bytes of one multipart part. */
function part(body: Buffer, name: string): Buffer | null {
  const header = body.indexOf(`name="${name}"`);
  if (header < 0) return null;
  const start = body.indexOf("\r\n\r\n", header) + 4;
  const end = body.indexOf("\r\n--", start);
  return body.subarray(start, end);
}

test("keeps a thumbnail made in the browser only when the box is ticked", async ({ page }) => {
  const uploads: Request[] = [];
  await page.route("**/api/v1/scene-analyses", async (route) => {
    uploads.push(route.request());
    const body = route.request().postDataBuffer() ?? Buffer.alloc(0);
    await route.fulfill({
      status: 201,
      json: { ...analysis, hasThumbnail: part(body, "thumbnail") !== null },
    });
  });

  await captureFrame(page);
  await page.getByRole("checkbox", { name: /Keep a small thumbnail/ }).check();
  await page.getByRole("button", { name: "Analyze scene" }).click();
  await expect(page.getByText(/with a small thumbnail/)).toBeVisible();

  const body = uploads[0].postDataBuffer() ?? Buffer.alloc(0);
  expect(part(body, "keepThumbnail")?.toString()).toBe("true");
  const thumbnail = part(body, "thumbnail");
  expect(thumbnail).not.toBeNull();
  // A real JPEG from this browser's canvas, within the API's limits.
  expect([...thumbnail!.subarray(0, 3)]).toEqual([0xff, 0xd8, 0xff]);
  expect(thumbnail!.length).toBeLessThanOrEqual(40_000);
  const size = await page.evaluate(
    async (bytes) => {
      const bitmap = await createImageBitmap(
        new Blob([new Uint8Array(bytes)], { type: "image/jpeg" }),
      );
      return [bitmap.width, bitmap.height];
    },
    [...thumbnail!],
  );
  expect(Math.max(...size)).toBe(320);

  // The next frame starts unticked.
  await page.getByRole("button", { name: "New frame" }).click();
  await captureWhenLive(page);
  await expect(page.getByRole("checkbox", { name: /Keep a small thumbnail/ })).not.toBeChecked();
});

test("opens history, an analysis and its saved settings; stars, gives feedback, deletes", async ({
  page,
}) => {
  // Real responses captured from the backend (src/test/captured/README.md).
  const analysisId = detail.id;
  const savedId = savedRecommendation.id;
  let saved = { ...savedRecommendation, favourite: false, feedback: null as unknown };
  const writes: { url: string; body: unknown }[] = [];
  let savedDeleted = false;

  await page.route(/\/api\/v1\/scene-analyses(\?.*)?$/, (route) => route.fulfill({ json: list }));
  await page.route(`**/api/v1/scene-analyses/${analysisId}`, (route) =>
    route.fulfill({
      json: { ...detail, savedRecommendations: savedDeleted ? [] : detail.savedRecommendations },
    }),
  );
  await page.route(`**/api/v1/scene-analyses/*/thumbnail`, (route) =>
    route.fulfill({ status: 404, json: { code: "RESOURCE_NOT_FOUND" } }),
  );
  await page.route(`**/api/v1/saved-recommendations/${savedId}**`, async (route) => {
    const request = route.request();
    if (request.method() === "DELETE") {
      savedDeleted = true;
      return route.fulfill({ status: 204 });
    }
    if (request.method() === "PUT") {
      const body = request.postDataJSON();
      writes.push({ url: new URL(request.url()).pathname, body });
      saved = request.url().endsWith("/favourite")
        ? { ...saved, favourite: body.favourite }
        : { ...saved, feedback: { ...body, comment: body.comment ?? null, updatedAt: "now" } };
    }
    return route.fulfill({ json: saved });
  });

  await page.goto("/history");
  await expect(page.getByRole("heading", { name: "History" })).toBeVisible();
  const items = page.getByRole("list", { name: "Analyses" }).getByRole("link");
  await expect(items).toHaveCount(2);
  await expect(items.first()).toContainText("1 starred");
  await items.first().click();

  await expect(page).toHaveURL(new RegExp(`/history/analysis\\?id=${analysisId}`));
  await expect(page.getByLabel("Note")).toHaveValue(/Golden hour/);
  await page.getByRole("link", { name: /Balanced/ }).click();

  await expect(page.getByRole("heading", { name: "Saved settings: Balanced" })).toBeVisible();
  await expect(page.getByRole("list", { name: "Recommended settings" })).toBeVisible();
  await page.getByRole("button", { name: "Star" }).click();
  await expect(page.getByRole("button", { name: "Starred" })).toBeVisible();

  await page.getByRole("checkbox", { name: "Too dark" }).check();
  await page.getByLabel("Comment (optional)").fill("Indoors at dusk");
  await page.getByRole("button", { name: "Send feedback" }).click();
  await expect(page.getByText(/your feedback is saved/)).toBeVisible();
  expect(writes).toEqual([
    { url: `/api/v1/saved-recommendations/${savedId}/favourite`, body: { favourite: true } },
    {
      url: `/api/v1/saved-recommendations/${savedId}/feedback`,
      body: { outcomes: ["TOO_DARK"], comment: "Indoors at dusk" },
    },
  ]);

  await page.getByRole("button", { name: "Delete saved settings" }).click();
  await page.getByRole("button", { name: "Delete permanently" }).click();
  await expect(page).toHaveURL(new RegExp(`/history/analysis\\?id=${analysisId}`));
  await expect(page.getByText(/None saved for this scene/)).toBeVisible();
});

test("compares two saved settings of one scene", async ({ page }) => {
  const analysisId = detail.id;
  const first = savedRecommendation;
  const second = {
    ...savedRecommendation,
    id: "e2e-saved-2",
    intent: "BOKEH",
    createdAt: "2026-12-18T17:30:00.000Z",
    recommendation: {
      ...savedRecommendation.recommendation,
      intent: "BOKEH",
      settings: savedRecommendation.recommendation.settings.map((s) =>
        s.setting === "APERTURE" ? { ...s, value: "4", display: "f/4" } : s,
      ),
    },
  };
  const summary = (s: {
    id: string;
    createdAt: string;
    intent: string;
    equipmentLabel: string;
    engineVersion: string;
  }) => ({
    id: s.id,
    createdAt: s.createdAt,
    intent: s.intent,
    equipmentLabel: s.equipmentLabel,
    engineVersion: s.engineVersion,
    favourite: false,
    hasFeedback: false,
  });
  await page.route(`**/api/v1/scene-analyses/${analysisId}`, (route) =>
    route.fulfill({
      json: {
        ...detail,
        hasThumbnail: false,
        savedRecommendations: [summary(second), summary(first)],
      },
    }),
  );
  await page.route("**/api/v1/saved-recommendations/*", (route) =>
    route.fulfill({
      json: route.request().url().endsWith(second.id) ? second : first,
    }),
  );

  await page.goto(`/history/analysis?id=${analysisId}`);
  await page.getByRole("link", { name: "Compare", exact: true }).click();
  await expect(page.getByRole("heading", { name: "Compare saved settings" })).toBeVisible();
  await expect(page.getByRole("status")).toHaveText("1 difference.");
  const aperture = page.getByRole("row", { name: /^Aperture/ });
  await expect(aperture).toContainText("Differs");
  await expect(aperture).toContainText("f/4");
  await page.getByRole("checkbox", { name: "Show only differences" }).check();
  await expect(page.getByRole("row")).toHaveCount(2);
});
