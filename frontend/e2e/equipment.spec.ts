import { expect, test, type Page } from "@playwright/test";
import cameraDetail from "../src/test/captured/camera-r6-mark-ii.json";
import cameras from "../src/test/captured/cameras-canon.json";
import equipmentList from "../src/test/captured/equipment-list.json";
import genericProfiles from "../src/test/captured/generic-profiles.json";
import intents from "../src/test/captured/intents.json";
import lensDetail from "../src/test/captured/lens-rf24-105.json";
import lenses from "../src/test/captured/lenses-for-r6-mark-ii.json";
import manufacturers from "../src/test/captured/manufacturers.json";
import savedKitRecommendation from "../src/test/captured/saved-kit-no-meter.json";
import { analysis } from "./support/analysis";
import { mockSignedIn } from "./support/session";

/**
 * Onboarding through to settings for a catalogue camera (PHASE-4-PLAN §14.3). The API is mocked
 * with real responses captured from the backend (src/test/captured/README.md), where the
 * catalogue's entries are still unverified: mock data for end-to-end tests only.
 */
const savedKit = equipmentList[0];

async function mockCatalogue(page: Page, posted: unknown[]) {
  let kits: unknown[] = [];
  await page.route(
    (url) => url.pathname === "/api/v1/manufacturers",
    (route) => route.fulfill({ json: manufacturers }),
  );
  await page.route(
    (url) => url.pathname === "/api/v1/cameras",
    (route) => route.fulfill({ json: cameras }),
  );
  await page.route(
    (url) => url.pathname.startsWith("/api/v1/cameras/"),
    (route) => route.fulfill({ json: cameraDetail }),
  );
  await page.route(
    (url) => url.pathname === "/api/v1/lenses",
    (route) => route.fulfill({ json: lenses }),
  );
  await page.route(
    (url) => url.pathname.startsWith("/api/v1/lenses/"),
    (route) => route.fulfill({ json: lensDetail }),
  );
  await page.route(
    (url) => url.pathname === "/api/v1/equipment",
    async (route) => {
      if (route.request().method() === "POST") {
        posted.push(route.request().postDataJSON());
        kits = [savedKit];
        return route.fulfill({ status: 201, json: savedKit });
      }
      return route.fulfill({ json: kits });
    },
  );
  await page.route("**/api/v1/equipment/generic-profiles", (route) =>
    route.fulfill({ json: genericProfiles }),
  );
}

test.beforeEach(async ({ page }) => {
  await mockSignedIn(page);
});

test("adds a catalogue camera at onboarding, then gets settings for it", async ({ page }) => {
  const posted: unknown[] = [];
  const recommendations: Record<string, unknown>[] = [];
  await mockCatalogue(page, posted);
  await page.route("**/api/v1/intents", (route) => route.fulfill({ json: intents }));
  await page.route("**/api/v1/scene-analyses", (route) =>
    route.fulfill({ status: 201, json: analysis }),
  );
  await page.route("**/api/v1/recommendations", async (route) => {
    recommendations.push(route.request().postDataJSON() as Record<string, unknown>);
    await route.fulfill({ json: savedKitRecommendation });
  });

  await page.goto("/equipment/new?welcome=1");
  await expect(
    page.getByRole("heading", { name: "Tell SceneSense about your camera" }),
  ).toBeVisible();
  await page.getByLabel("Manufacturer").selectOption("CANON");
  const body = page.getByRole("radio", { name: /EOS R6 Mark II/ });
  await expect(body.locator("xpath=ancestor::label")).toContainText("Unverified");
  await body.check();
  await expect(page.getByRole("link", { name: /EOS R6 Mark II specifications/ })).toBeVisible();
  await page.getByRole("checkbox", { name: /RF24-105mm/ }).check();
  await page.getByLabel("Name for this kit").fill("Travel kit");
  await page.getByRole("button", { name: "Save equipment" }).click();

  await expect(page).toHaveURL(/\/home$/);
  expect(posted[0]).toEqual({
    nickname: "Travel kit",
    camera: { catalogueId: "canon-eos-r6-mark-ii" },
    lenses: [{ catalogueId: "canon-rf24-105mm-f4-7-1-is-stm" }],
  });

  // The Analyzer: the new kit is the default, so it's already chosen.
  await page.goto("/analyze");
  await page.getByRole("button", { name: "Start camera" }).click();
  const camera = page.getByRole("dialog", { name: "Camera" });
  const video = camera.getByLabel("Live camera preview");
  await expect
    .poll(() => video.evaluate((v: HTMLVideoElement) => v.readyState >= 2 && v.videoWidth > 0))
    .toBe(true);
  await camera.getByRole("button", { name: "Capture frame" }).click();
  await page.getByRole("button", { name: "Analyze scene" }).click();

  const picker = page.getByLabel("Your equipment");
  await expect(picker).toHaveValue(`saved:${savedKit.id}:0`);
  await expect(picker).toHaveAccessibleDescription(
    "Camera: Unverified specification. Lens: Unverified specification.",
  );
  await page.getByRole("button", { name: "Get camera settings" }).click();
  await expect(page.getByRole("list", { name: "Recommended settings" })).toBeVisible();
  await expect(
    page.getByRole("article", { name: "Aperture" }).getByText("Unverified specification"),
  ).toBeVisible();
  const mode = page.getByRole("article", { name: "Shooting mode" });
  await expect(mode.getByText(/On your camera:/)).toHaveText("On your camera: Av");
  await expect(mode.getByText("Unverified name")).toBeVisible();
  expect(recommendations[0]).toMatchObject({
    sceneAnalysisId: "e2e-analysis",
    equipment: { savedEquipmentId: savedKit.id, lensIndex: 0 },
  });
});
