import { defineConfig, devices } from "@playwright/test";

/**
 * Browser end-to-end tests for flows jsdom can't run, starting with the camera (Phase 2).
 *
 * Chromium's fake capture device stands in for a phone camera: it streams a generated test
 * pattern, so the real getUserMedia, <video> playback, canvas capture and JPEG encoding all run.
 * The API is mocked at the network layer (e2e/support/session.ts), so no backend is needed.
 * Run `npm run build` first; the tests use the production server.
 *
 * Set PLAYWRIGHT_CHANNEL=chrome to use an installed Chrome instead of Playwright's Chromium.
 */
const port = Number(process.env.E2E_PORT ?? 3100);

export default defineConfig({
  testDir: "./e2e",
  fullyParallel: true,
  forbidOnly: Boolean(process.env.CI),
  retries: process.env.CI ? 1 : 0,
  reporter: process.env.CI ? [["github"], ["html", { open: "never" }]] : "list",
  use: {
    baseURL: `http://localhost:${port}`,
    trace: "retain-on-failure",
  },
  projects: [
    {
      name: "android-chromium",
      use: {
        ...devices["Pixel 7"],
        channel: process.env.PLAYWRIGHT_CHANNEL || undefined,
        permissions: ["camera"],
        launchOptions: {
          args: ["--use-fake-device-for-media-stream", "--use-fake-ui-for-media-stream"],
        },
      },
    },
  ],
  webServer: {
    command: `npm run start -- --port ${port}`,
    url: `http://localhost:${port}/login`,
    reuseExistingServer: !process.env.CI,
    timeout: 120_000,
  },
});
