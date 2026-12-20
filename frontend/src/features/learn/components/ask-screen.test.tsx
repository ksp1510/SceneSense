import { screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { http, HttpResponse } from "msw";
import { beforeEach, describe, expect, it } from "vitest";
import { problem, testAnswer } from "@/test/fixtures";
import { server } from "@/test/msw-server";
import { renderWithClient } from "@/test/render";
import { AskScreen } from "./ask-screen";

let bodies: unknown[];

beforeEach(() => {
  bodies = [];
});

function mockAsk(respond: () => Response) {
  server.use(
    http.post("*/api/v1/knowledge/ask", async ({ request }) => {
      bodies.push(await request.json());
      return respond();
    }),
  );
}

async function askQuestion(text: string) {
  const user = userEvent.setup();
  renderWithClient(<AskScreen />);
  await user.type(screen.getByRole("textbox", { name: "Your question" }), text);
  await user.click(screen.getByRole("button", { name: "Ask" }));
  return user;
}

describe("AskScreen", () => {
  it("shows a cited answer with links to the guide sections and the draft notice", async () => {
    mockAsk(() => HttpResponse.json(testAnswer));
    await askQuestion("  How do I blur the background?  ");

    const answer = await screen.findByRole("region", { name: "Answer" });
    expect(within(answer).getByText(/Open the aperture/)).toBeInTheDocument();
    expect(within(answer).getAllByRole("link", { name: "Source 1" })).toHaveLength(2);
    expect(within(answer).getByRole("link", { name: "Source 2" })).toHaveAttribute(
      "href",
      "#source-2",
    );
    const sources = within(answer).getByRole("list", { name: "Sources for this answer" });
    expect(within(sources).getByRole("link", { name: "Blurring the background" })).toHaveAttribute(
      "href",
      "/learn/guide?slug=aperture#background-blur",
    );
    expect(within(sources).getAllByText("Not yet reviewed")).toHaveLength(2);
    expect(within(answer).getByRole("note")).toHaveTextContent("not yet reviewed");
    expect(bodies).toEqual([{ question: "How do I blur the background?" }]);
  });

  it("says when the guides don't cover a question and offers a search", async () => {
    mockAsk(() =>
      HttpResponse.json({
        ...testAnswer,
        question: "Best lens for weddings?",
        status: "NOT_COVERED",
        paragraphs: [],
        citations: [],
        basedOnDrafts: false,
      }),
    );
    await askQuestion("Best lens for weddings?");
    const answer = await screen.findByRole("region", { name: "Answer" });
    expect(answer).toHaveTextContent("don't cover that yet");
    expect(within(answer).getByRole("link", { name: "Search the guides instead" })).toHaveAttribute(
      "href",
      "/learn?q=Best%20lens%20for%20weddings%3F",
    );
  });

  it("refuses a question that is too short without asking the server", async () => {
    mockAsk(() => HttpResponse.json(testAnswer));
    await askQuestion("hi");
    expect(screen.getByRole("alert")).toHaveTextContent("3 to 300 characters");
    expect(bodies).toHaveLength(0);
  });

  it("explains when asking isn't available or the limit is reached", async () => {
    mockAsk(() =>
      problem(
        503,
        "ANSWER_UNAVAILABLE",
        "Ask SceneSense isn't set up on this server. Searching the guides still works.",
      ),
    );
    const user = await askQuestion("What is aperture?");
    expect(await screen.findByText(/isn't set up on this server/)).toBeInTheDocument();

    mockAsk(() =>
      problem(
        429,
        "RATE_LIMITED",
        "You've asked a lot of questions in a short time. Try again later.",
      ),
    );
    await user.click(screen.getByRole("button", { name: "Ask" }));
    expect(await screen.findByText(/asked a lot of questions/)).toBeInTheDocument();
  });

  it("disables the button while waiting for the answer", async () => {
    let release: () => void = () => {};
    server.use(
      http.post(
        "*/api/v1/knowledge/ask",
        () =>
          new Promise<Response>((resolve) => {
            release = () => resolve(HttpResponse.json(testAnswer));
          }),
      ),
    );
    await askQuestion("What is aperture?");
    expect(await screen.findByRole("button", { name: "Asking…" })).toBeDisabled();
    release();
    expect(await screen.findByRole("region", { name: "Answer" })).toBeInTheDocument();
  });
});
