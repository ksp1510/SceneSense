import { expect, test } from "@playwright/test";
import { denyCamera, liveTrackCount, mockSignedIn, trackStreams } from "./support/session";

test.beforeEach(async ({ page }) => {
  await mockSignedIn(page);
});

test("captures a still frame from the live camera", async ({ page }) => {
  await trackStreams(page);
  await page.goto("/analyze");

  await page.getByRole("button", { name: "Start camera" }).click();
  const camera = page.getByRole("dialog", { name: "Camera" });
  await expect(camera.getByText("Camera on", { exact: true })).toBeVisible();
  await expect(camera.getByTestId("composition-grid")).toBeVisible();

  // The preview is really playing frames from the (fake) device.
  const video = camera.getByLabel("Live camera preview");
  await expect
    .poll(() => video.evaluate((v: HTMLVideoElement) => v.readyState >= 2 && v.videoWidth > 0))
    .toBe(true);

  await camera.getByRole("button", { name: "Capture frame" }).click();

  await expect(page.getByRole("heading", { name: "Captured frame" })).toBeVisible();
  await expect(camera).toBeHidden();
  expect(await liveTrackCount(page)).toBe(0);

  // The capture is a decodable JPEG no larger than the analysis size.
  const image = page.getByRole("img", { name: "The frame you captured" });
  const size = await image.evaluate(async (img: HTMLImageElement) => {
    await img.decode();
    return { width: img.naturalWidth, height: img.naturalHeight };
  });
  expect(size.width).toBeGreaterThan(0);
  expect(Math.max(size.width, size.height)).toBeLessThanOrEqual(1536);
  await expect(page.getByTestId("capture-details")).toHaveText(
    new RegExp(`^${size.width} × ${size.height} · \\d+(\\.\\d)? (B|KB|MB) · JPEG$`),
  );

  await page.getByRole("button", { name: "Retake" }).click();
  await expect(page.getByRole("dialog", { name: "Camera" })).toBeVisible();
});

test("closing the camera stops every track", async ({ page }) => {
  await trackStreams(page);
  await page.goto("/analyze");
  await page.getByRole("button", { name: "Start camera" }).click();
  await expect(page.getByText("Camera on", { exact: true })).toBeVisible();
  expect(await liveTrackCount(page)).toBe(1);

  await page.getByRole("button", { name: "Close camera" }).click();

  await expect(page.getByRole("button", { name: "Start camera" })).toBeVisible();
  expect(await liveTrackCount(page)).toBe(0);
});

test("leaving the analyzer stops the camera", async ({ page }) => {
  await trackStreams(page);
  await page.goto("/home");
  await page.getByRole("link", { name: "Analyze", exact: true }).click();
  await page.getByRole("button", { name: "Start camera" }).click();
  await expect(page.getByText("Camera on", { exact: true })).toBeVisible();

  // Client-side navigation (same document), so the recorded streams survive to be checked.
  await page.goBack();

  await expect(page).toHaveURL(/\/home$/);
  await expect.poll(() => liveTrackCount(page)).toBe(0);
});

test("hiding the page pauses the camera", async ({ page }) => {
  await trackStreams(page);
  await page.goto("/analyze");
  await page.getByRole("button", { name: "Start camera" }).click();
  await expect(page.getByText("Camera on", { exact: true })).toBeVisible();

  await page.evaluate(() => {
    Object.defineProperty(document, "visibilityState", { configurable: true, value: "hidden" });
    document.dispatchEvent(new Event("visibilitychange"));
  });

  await expect(page.getByRole("heading", { name: "Camera paused" })).toBeVisible();
  expect(await liveTrackCount(page)).toBe(0);
});

test("explains a blocked camera", async ({ page }) => {
  await denyCamera(page);
  await page.goto("/analyze");
  await page.getByRole("button", { name: "Start camera" }).click();

  await expect(
    page.getByRole("alert").filter({ hasText: "Camera access is blocked" }),
  ).toBeVisible();
  await expect(page.getByRole("button", { name: "Try again" })).toBeVisible();
});
