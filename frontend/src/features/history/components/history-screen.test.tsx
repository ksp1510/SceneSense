import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { http, HttpResponse } from "msw";
import { beforeEach, describe, expect, it } from "vitest";
import { testHistoryItem } from "@/test/fixtures";
import { server } from "@/test/msw-server";
import { renderWithClient } from "@/test/render";
import { HistoryScreen } from "./history-screen";

let queries: URLSearchParams[];

beforeEach(() => {
  queries = [];
});

function mockList(handler: (q: URLSearchParams) => Record<string, unknown>) {
  server.use(
    http.get("*/api/v1/scene-analyses", ({ request }) => {
      const q = new URL(request.url).searchParams;
      queries.push(q);
      return HttpResponse.json(handler(q));
    }),
  );
}

describe("HistoryScreen", () => {
  it("lists analyses newest first and loads more with the cursor", async () => {
    const user = userEvent.setup();
    mockList((q) =>
      q.get("cursor") === "next-1"
        ? { items: [testHistoryItem("a1")], nextCursor: null, total: 3 }
        : {
            items: [
              testHistoryItem("a3", {
                noteExcerpt: "Golden hour",
                savedCount: 2,
                favouriteCount: 1,
              }),
              testHistoryItem("a2", { sceneCategory: "PORTRAIT", primarySubject: "A child" }),
            ],
            nextCursor: "next-1",
            total: 3,
          },
    );
    renderWithClient(<HistoryScreen />);

    const list = await screen.findByRole("list", { name: "Analyses" });
    const links = within(list).getAllByRole("link");
    expect(links).toHaveLength(2);
    expect(links[0]).toHaveAttribute("href", "/history/analysis?id=a3");
    expect(links[0]).toHaveTextContent("Landscape");
    expect(links[0]).toHaveTextContent("Golden hour");
    expect(links[0]).toHaveTextContent("2 saved");
    expect(links[0]).toHaveTextContent("1 starred");
    expect(links[1]).toHaveTextContent("A child");

    await user.click(screen.getByRole("button", { name: "Load more" }));
    await waitFor(() => expect(within(list).getAllByRole("link")).toHaveLength(3));
    expect(screen.queryByRole("button", { name: "Load more" })).not.toBeInTheDocument();
  });

  it("filters to favourites", async () => {
    const user = userEvent.setup();
    mockList((q) =>
      q.get("favourites") === "true"
        ? { items: [], nextCursor: null, total: 0 }
        : { items: [testHistoryItem("a1")], nextCursor: null, total: 1 },
    );
    renderWithClient(<HistoryScreen />);
    await screen.findByRole("list", { name: "Analyses" });
    await user.click(screen.getByRole("button", { name: "Favourites" }));
    expect(await screen.findByText(/No favourites yet/)).toBeInTheDocument();
    expect(queries.at(-1)?.get("favourites")).toBe("true");
  });

  it("explains history when it is empty", async () => {
    mockList(() => ({ items: [], nextCursor: null, total: 0 }));
    renderWithClient(<HistoryScreen />);
    expect(await screen.findByText("No analyses yet.")).toBeInTheDocument();
    expect(screen.getByText(/delete one at a time or all of them/)).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Delete all history" })).not.toBeInTheDocument();
  });

  it("deletes all history only after a confirmation that names the count", async () => {
    const user = userEvent.setup();
    let deleted: string | null = null;
    let items = [testHistoryItem("a1"), testHistoryItem("a2")];
    mockList(() => ({ items, nextCursor: null, total: items.length }));
    server.use(
      http.delete("*/api/v1/scene-analyses", ({ request }) => {
        deleted = new URL(request.url).searchParams.get("confirm");
        items = [];
        return new HttpResponse(null, { status: 204 });
      }),
    );
    renderWithClient(<HistoryScreen />);
    await user.click(await screen.findByRole("button", { name: "Delete all history" }));
    expect(screen.getByText(/Delete all 2 analyses/)).toBeInTheDocument();
    expect(deleted).toBeNull();
    await user.click(screen.getByRole("button", { name: "Delete everything" }));
    expect(await screen.findByText("No analyses yet.")).toBeInTheDocument();
    expect(deleted).toBe("all");
  });

  it("shows when history can't be loaded", async () => {
    server.use(http.get("*/api/v1/scene-analyses", () => HttpResponse.error()));
    renderWithClient(<HistoryScreen />);
    expect(await screen.findByRole("alert")).toHaveTextContent(/couldn't be loaded/);
  });
});
