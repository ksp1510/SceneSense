import { expect, test } from "@playwright/test";
import guide from "../src/test/captured/knowledge-guide-aperture.json";
import related from "../src/test/captured/knowledge-related.json";
import search from "../src/test/captured/knowledge-search.json";
import topics from "../src/test/captured/knowledge-topics.json";
import intents from "../src/test/captured/intents.json";
import recommendation from "../src/test/captured/recommendation-learn-more.json";
import saved from "../src/test/captured/saved-recommendation.json";
import { mockSignedIn } from "./support/session";

test.beforeEach(async ({ page }) => {
  await mockSignedIn(page);
  await page.route("**/api/v1/knowledge/topics", (route) => route.fulfill({ json: topics }));
  await page.route("**/api/v1/knowledge/guides/aperture", (route) =>
    route.fulfill({ json: guide }),
  );
});

test("searches the guides and opens a guide at the section", async ({ page }) => {
  const searches: string[] = [];
  await page.route("**/api/v1/knowledge/search?**", (route) => {
    searches.push(new URL(route.request().url()).search);
    return route.fulfill({ json: search });
  });

  await page.goto("/learn");
  const topicList = page.getByRole("list", { name: "Topics" });
  await expect(
    topicList.getByRole("listitem").filter({ has: page.getByRole("heading") }),
  ).toHaveCount(15);
  await expect(topicList.getByText("Not yet reviewed").first()).toBeVisible();

  await page.getByRole("searchbox", { name: "Search the guides" }).fill("blurry background");
  await page.getByRole("button", { name: "Search" }).click();
  await expect(page).toHaveURL(/\/learn\?q=blurry%20background$/);
  await expect(page.getByRole("note")).toContainText("keywords only");
  const results = page.getByRole("list", { name: "Matching sections" });
  await expect(results.getByRole("link")).toHaveCount(search.items.length);
  expect(searches[0]).toBe("?q=blurry+background");

  await page.getByRole("button", { name: "Clear" }).click();
  await topicList.getByRole("link", { name: "Aperture", exact: true }).click();
  await expect(page.getByRole("heading", { level: 1, name: "Aperture" })).toBeVisible();
  await expect(page.getByText(/Not yet reviewed\. This guide is a draft/)).toBeVisible();
  await page
    .getByRole("navigation", { name: "In this guide" })
    .getByRole("link", { name: "Why not always f/22" })
    .click();
  await expect(page).toHaveURL(/#diffraction$/);
  await expect(
    page.getByRole("heading", { level: 2, name: "Why not always f/22" }),
  ).toBeInViewport();
  await expect(page.getByRole("link", { name: /F-number, Wikipedia/ })).toHaveAttribute(
    "href",
    "https://en.wikipedia.org/wiki/F-number",
  );
});

test("goes from a setting's Learn more link to the guide section, with related reading", async ({
  page,
}) => {
  await page.route("**/api/v1/intents", (route) => route.fulfill({ json: intents }));
  await page.route(`**/api/v1/saved-recommendations/${saved.id}`, (route) =>
    route.fulfill({ json: { ...saved, recommendation } }),
  );
  await page.route("**/api/v1/knowledge/related?**", (route) => route.fulfill({ json: related }));

  await page.goto(`/history/saved?id=${saved.id}`);
  await expect(page.getByRole("heading", { name: "Related reading" })).toBeVisible();
  await expect(
    page.getByRole("list", { name: "Guide sections for this scene" }).getByRole("link"),
  ).toHaveCount(related.items.length);

  const aperture = page.getByRole("article", { name: "Aperture", exact: true });
  await aperture.getByRole("link", { name: "Sharpness across the frame" }).click();
  await expect(page).toHaveURL(/\/learn\/guide\?slug=aperture#lens-sharpness$/);
  await expect(
    page.getByRole("heading", { level: 2, name: "Sharpness across the frame" }),
  ).toBeInViewport();
});
