import type { Page } from "@playwright/test";

/** Mock data for end-to-end tests only. */
const testUser = {
  id: "e2e-user",
  email: "e2e@example.com",
  displayName: "E2E",
  roles: ["USER"],
  preferences: { experienceLevel: "BEGINNER", preferredUnits: "METRIC" },
  createdAt: "2026-12-01T10:00:00Z",
};

/**
 * Makes the app believe a session exists: the refresh call returns an access token and /users/me
 * returns the user. Any other API call fails loudly, so a test can't silently depend on it.
 */
export async function mockSignedIn(page: Page) {
  await page.route("**/api/v1/**", async (route) => {
    const url = new URL(route.request().url());
    if (url.pathname === "/api/v1/auth/refresh") {
      return route.fulfill({
        json: { accessToken: "e2e-token", tokenType: "Bearer", expiresIn: 900, user: testUser },
      });
    }
    if (url.pathname === "/api/v1/users/me") {
      return route.fulfill({ json: testUser });
    }
    return route.fulfill({ status: 501, json: { detail: `Unmocked ${url.pathname}` } });
  });
}

/**
 * Records every stream the page opens, so a test can check the camera was really stopped (every
 * track "ended") rather than only hidden.
 */
export async function trackStreams(page: Page) {
  await page.addInitScript(() => {
    const opened: MediaStream[] = [];
    (window as unknown as { __streams: MediaStream[] }).__streams = opened;
    const original = navigator.mediaDevices.getUserMedia.bind(navigator.mediaDevices);
    navigator.mediaDevices.getUserMedia = async (constraints) => {
      const stream = await original(constraints);
      opened.push(stream);
      return stream;
    };
  });
}

export function liveTrackCount(page: Page): Promise<number> {
  return page.evaluate(
    () =>
      (window as unknown as { __streams: MediaStream[] }).__streams
        .flatMap((stream) => stream.getTracks())
        .filter((track) => track.readyState === "live").length,
  );
}

/** Makes getUserMedia fail the way a browser does when the user blocks the camera. */
export async function denyCamera(page: Page) {
  await page.addInitScript(() => {
    navigator.mediaDevices.getUserMedia = () =>
      Promise.reject(new DOMException("Permission denied", "NotAllowedError"));
  });
}
