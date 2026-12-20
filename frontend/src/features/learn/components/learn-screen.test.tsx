import { screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { http, HttpResponse } from "msw";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { problem, testSearchHit, testTopics } from "@/test/fixtures";
import { server } from "@/test/msw-server";
import { navigation, nextNavigationMock } from "@/test/next-navigation";
import { renderWithClient } from "@/test/render";
import { LearnScreen } from "./learn-screen";

vi.mock("next/navigation", () => nextNavigationMock());

let searches: URLSearchParams[];

beforeEach(() => {
  navigation.reset();
  searches = [];
  server.use(http.get("*/api/v1/knowledge/topics", () => HttpResponse.json(testTopics)));
});

function mockSearch(body: Record<string, unknown>) {
  server.use(
    http.get("*/api/v1/knowledge/search", ({ request }) => {
      searches.push(new URL(request.url).searchParams);
      return HttpResponse.json(body);
    }),
  );
}

describe("LearnScreen", () => {
  it("lists topics with their guides and labels drafts", async () => {
    renderWithClient(<LearnScreen />);
    const topics = await screen.findByRole("list", { name: "Topics" });
    const link = within(topics).getByRole("link", { name: "Aperture" });
    expect(link).toHaveAttribute("href", "/learn/guide?slug=aperture");
    expect(within(topics).getByText("Not yet reviewed")).toBeInTheDocument();
    expect(within(topics).getByText("No guide yet.")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: /Ask SceneSense/ })).toHaveAttribute(
      "href",
      "/learn/ask",
    );
  });

  it("searches, keeps the query in the address and links to the section", async () => {
    const user = userEvent.setup();
    mockSearch({
      query: "background blur",
      mode: "SEMANTIC_AND_KEYWORD",
      items: [testSearchHit("background-blur", { matchedBy: ["SEMANTIC", "KEYWORD"] })],
    });
    renderWithClient(<LearnScreen />);
    await user.type(
      screen.getByRole("searchbox", { name: "Search the guides" }),
      " background blur ",
    );
    await user.click(screen.getByRole("button", { name: "Search" }));

    const results = await screen.findByRole("list", { name: "Matching sections" });
    expect(within(results).getByRole("link")).toHaveAttribute(
      "href",
      "/learn/guide?slug=aperture#background-blur",
    );
    expect(searches[0].get("q")).toBe("background blur");
    expect(searches[0].has("topic")).toBe(false);
    expect(navigation.router.replace).toHaveBeenCalledWith("/learn?q=background%20blur");
    expect(screen.queryByRole("note")).not.toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Clear" }));
    expect(await screen.findByRole("list", { name: "Topics" })).toBeInTheDocument();
    expect(navigation.router.replace).toHaveBeenLastCalledWith("/learn");
  });

  it("starts from a query in the address and says when only keywords matched", async () => {
    mockSearch({ query: "iso", mode: "KEYWORD_ONLY", items: [] });
    renderWithClient(<LearnScreen initialQuery="iso" />);
    expect(await screen.findByRole("note")).toHaveTextContent("keywords only");
    expect(screen.getByText(/Nothing in the guides matches/)).toBeInTheDocument();
  });

  it("refuses a one-letter search without calling the API", async () => {
    const user = userEvent.setup();
    mockSearch({ query: "a", mode: "KEYWORD_ONLY", items: [] });
    renderWithClient(<LearnScreen />);
    await user.type(screen.getByRole("searchbox"), "a");
    await user.click(screen.getByRole("button", { name: "Search" }));
    expect(screen.getByRole("alert")).toHaveTextContent("at least 2 characters");
    expect(searches).toHaveLength(0);
  });

  it("shows the server's message when searching is limited", async () => {
    server.use(
      http.get("*/api/v1/knowledge/search", () =>
        problem(429, "RATE_LIMITED", "You've searched a lot in a short time. Try again later."),
      ),
    );
    renderWithClient(<LearnScreen initialQuery="aperture" />);
    expect(await screen.findByRole("alert")).toHaveTextContent(/searched a lot|try again/i);
  });
});
